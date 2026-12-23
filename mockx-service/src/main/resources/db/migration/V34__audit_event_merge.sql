-- V34（2026-12-23 方案 E，用户裁决「直接改」）：action + resource_type 合并为单一事件身份 event。
-- 一个事件类型 = 一类可审写操作 = 恰好对应一个写端点（AuditWriteFilter 显式映射表值域）。
-- 回填为精选 CASE 映射（启发式时代的历史行按语义就近归入；同 action 的多端点历史行不可区分，
-- 就近粗标，90 天保留期自然滚尽）；新行由显式端点映射表精确入册。

alter table audit_logs add column event varchar(48);

update audit_logs set event = case
    when resource_type = 'WORKSPACE' and action = 'ADMIN_DELETE_WORKSPACE' then 'WORKSPACE_DELETE'
    when resource_type = 'WORKSPACE' and action = 'ADMIN_TRANSFER_WORKSPACE' then 'WORKSPACE_TRANSFER'
    when resource_type = 'ANNOUNCEMENT' and action = 'ADMIN_UPSERT_ANNOUNCEMENT' then 'ANNOUNCEMENT_UPSERT'
    when resource_type = 'ANNOUNCEMENT' and action = 'ADMIN_DELETE_ANNOUNCEMENT' then 'ANNOUNCEMENT_DELETE'
    when resource_type = 'SETTING' and action = 'SETTINGS_UPDATE' then 'SETTING_UPDATE'
    when resource_type = 'USER' and action = 'REGISTER' then 'USER_REGISTER'
    when resource_type = 'API_KEY' and action = 'DELETE' then 'API_KEY_REVOKE'
    else resource_type || '_' || action
end;

-- 回填值域守卫：任何未映射组合直接失败（防止枚举与历史数据漂移）
do $$
begin
    if exists (select 1 from audit_logs where event not in (
        'SERVER_CREATE','SERVER_UPDATE','SERVER_DELETE','SERVER_START','SERVER_STOP','SERVER_RESTART','SERVER_REQUEST_RECORD',
        'ENDPOINT_CREATE','ENDPOINT_UPDATE','ENDPOINT_DELETE',
        'SCENE_CREATE','SCENE_UPDATE','SCENE_DELETE',
        'API_KEY_CREATE','API_KEY_REVOKE',
        'TEMPLATE_CREATE','TEMPLATE_INSTANTIATE','TEMPLATE_IMPORT','TEMPLATE_DELETE',
        'ATTACHMENT_CREATE','ATTACHMENT_DELETE',
        'CONVERSATION_CREATE','CONVERSATION_UPDATE','CONVERSATION_DELETE','CONVERSATION_ARCHIVE','CONVERSATION_RESTORE','CONVERSATION_PLAN_EXECUTE',
        'WORKSPACE_CREATE','WORKSPACE_UPDATE','WORKSPACE_DELETE','WORKSPACE_TRANSFER',
        'WORKSPACE_MEMBER_INVITE','WORKSPACE_MEMBER_REMOVE','WORKSPACE_MEMBER_ROLE',
        'USER_CREATE','USER_UPDATE','USER_DELETE','USER_ENABLE','USER_DISABLE','USER_PASSWORD_RESET','USER_PROFILE_UPDATE','USER_PASSWORD_CHANGE','USER_REGISTER',
        'SETTING_UPDATE',
        'ANNOUNCEMENT_UPSERT','ANNOUNCEMENT_DELETE'
    )) then
        raise exception 'audit event backfill produced unmapped values';
    end if;
end $$;

alter table audit_logs alter column event set not null;

drop index if exists idx_audit_logs_resource_type_resource_id;
create index idx_audit_logs_event on audit_logs (event, resource_id);

alter table audit_logs drop column action;
alter table audit_logs drop column resource_type;
