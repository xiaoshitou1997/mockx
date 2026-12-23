-- V35（2026-12-23 结构终稿波）：审计输入/输出 + 归属收敛 + 软删/审计列收敛 + 守卫补齐 + 载体形态统一。
-- 设计真源：mockx-tmp/tasks/schema-redesign/DESIGN.md（四项裁决 + 管理面范围裁决 + workspace/env 复议保留）。
-- 本文件一次性承载全波；历史粗标行与空载荷行靠 90 天保留期自然滚尽。

-- ============ 1. audit_logs（谁·何时·做了什么·输入·输出） ============
drop index if exists idx_audit_logs_workspace_id_created_at;
drop index if exists idx_audit_logs_event;
alter table audit_logs drop column workspace_id;
alter table audit_logs drop column resource_id;
alter table audit_logs drop column resource_name;
alter table audit_logs drop column created_by;
alter table audit_logs drop column updated_by;
alter table audit_logs add column request_payload jsonb;
alter table audit_logs add column response_payload jsonb;
create index idx_audit_logs_event on audit_logs (event);
create index idx_audit_logs_actor_created on audit_logs (actor_id, created_at);

-- 历史载荷含非 JSON 文本（协议原文/转义残片），宽容清洗：无效载荷置 NULL，保留期自然滚尽
create or replace function pg_temp.try_jsonb(t text) returns jsonb language plpgsql immutable as $f$
begin
    return t::jsonb;
exception when others then
    return null;
end $f$;
-- ============ 2. request_logs（随审计删工作区 + 载荷 jsonb） ============
drop index if exists idx_request_logs_workspace_id;
alter table request_logs drop column workspace_id;
alter table request_logs drop column created_by;
alter table request_logs drop column updated_by;
alter table request_logs alter column request_payload drop not null;
alter table request_logs alter column request_payload type jsonb using pg_temp.try_jsonb(request_payload);
alter table request_logs alter column response_payload type jsonb using pg_temp.try_jsonb(response_payload);

-- ============ 3. servers（归属归 workspace + 端口库级守卫） ============
drop index if exists idx_servers_user_id;
alter table servers drop column user_id;
alter table servers drop column created_by;
alter table servers drop column updated_by;
alter table servers alter column panels_json type jsonb using pg_temp.try_jsonb(panels_json);
do $$ begin
    if exists (select 1 from servers group by port having count(*) > 1) then
        raise exception 'servers: duplicate port among active rows, clean before uk_servers_port';
    end if;
end $$;
create unique index uk_servers_port on servers (port);

-- ============ 4. templates（审计列收敛 + scope 归属规则库级化） ============
alter table templates drop column created_by;
alter table templates drop column updated_by;
alter table templates alter column panels_json type jsonb using pg_temp.try_jsonb(panels_json);
do $$ begin
    if exists (select 1 from templates where
        (scope = 'USER' and user_id is null)
        or (scope = 'WORKSPACE' and workspace_id is null)
        or (scope = 'SYSTEM' and (user_id is not null or workspace_id is not null))) then
        raise exception 'templates: existing rows violate scope/ownership rule';
    end if;
end $$;
alter table templates add constraint ck_templates_scope_owner check (
    (scope = 'USER' and user_id is not null)
    or (scope = 'WORKSPACE' and workspace_id is not null)
    or (scope = 'SYSTEM' and user_id is null and workspace_id is null));

-- ============ 5. 子表回归 conversation 单锚 ============
drop index if exists idx_agent_runs_server_id;
alter table agent_runs drop column server_id;
alter table agent_runs drop column user_id;
alter table agent_runs drop column deleted;
alter table agent_runs drop column created_by;
alter table agent_runs drop column updated_by;

alter table conversation_messages drop column server_id;
alter table conversation_messages drop column user_id;
alter table conversation_messages drop column deleted;
alter table conversation_messages drop column created_by;
alter table conversation_messages drop column updated_by;

alter table mock_plans drop column server_id;
alter table mock_plans drop column user_id;
alter table mock_plans drop column deleted;
alter table mock_plans drop column created_by;
alter table mock_plans drop column updated_by;
alter table mock_plans alter column content_json type jsonb using pg_temp.try_jsonb(content_json);
alter table mock_plans alter column validation_result type jsonb using pg_temp.try_jsonb(validation_result);

-- ============ 6. attachments（server 真源锚保留，仅审计列） ============
alter table attachments drop column created_by;
alter table attachments drop column updated_by;

-- ============ 7. agent_run_operations（不可变记录去软删 + jsonb + 步骤唯一） ============
alter table agent_run_operations drop column deleted;
alter table agent_run_operations drop column created_by;
alter table agent_run_operations drop column updated_by;
alter table agent_run_operations alter column arguments type jsonb using pg_temp.try_jsonb(arguments);
alter table agent_run_operations alter column result type jsonb using pg_temp.try_jsonb(result);
delete from agent_run_operations a using agent_run_operations b
    where a.agent_run_id = b.agent_run_id and a.sequence = b.sequence and a.id > b.id;
create unique index uk_agent_run_operations_run_seq on agent_run_operations (agent_run_id, sequence);

-- ============ 8. workspace_members（关系硬删 + 成员唯一） ============
alter table workspace_members drop column deleted;
alter table workspace_members drop column created_by;
alter table workspace_members drop column updated_by;
delete from workspace_members a using workspace_members b
    where a.user_id = b.user_id and a.workspace_id = b.workspace_id and a.id > b.id;
create unique index uk_workspace_members_user_workspace on workspace_members (user_id, workspace_id);

-- ============ 9. 模板子表 / 端点 / 场景 / 会话 / 工作区 / api_keys（审计列收敛） ============
alter table template_endpoints drop column deleted;
alter table template_endpoints drop column created_by;
alter table template_endpoints drop column updated_by;
alter table template_scenes drop column deleted;
alter table template_scenes drop column created_by;
alter table template_scenes drop column updated_by;
alter table endpoints drop column created_by;
alter table endpoints drop column updated_by;
alter table scenes drop column created_by;
alter table scenes drop column updated_by;
alter table conversations drop column created_by;
alter table conversations drop column updated_by;
alter table workspaces drop column created_by;
alter table workspaces drop column updated_by;
alter table api_keys drop column created_by;
alter table api_keys drop column updated_by;

-- ============ 10. system_settings（时区统一）/ diameter（静态字典去审计列） ============
alter table system_settings alter column created_at type timestamptz using created_at at time zone 'UTC';
alter table system_settings alter column updated_at type timestamptz using updated_at at time zone 'UTC';
alter table diameter_avp_definitions drop column created_by;
alter table diameter_avp_definitions drop column updated_by;
