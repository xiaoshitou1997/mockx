-- V3：业务表补审计操作人列（created_by / updated_by）
-- 背景：java-guide「数据库与事务」基线要求业务表统一 created_at/updated_at/created_by/updated_by；
-- 操作人由 JPA Auditing（AuditorAware 取当前登录主体）自动填充，无认证主体的写入保持 NULL。
-- 幂等：if not exists 保证重复执行安全。

alter table if exists servers add column if not exists created_by bigint;
alter table if exists servers add column if not exists updated_by bigint;
alter table if exists endpoints add column if not exists created_by bigint;
alter table if exists endpoints add column if not exists updated_by bigint;
alter table if exists scenes add column if not exists created_by bigint;
alter table if exists scenes add column if not exists updated_by bigint;
alter table if exists users add column if not exists created_by bigint;
alter table if exists users add column if not exists updated_by bigint;
alter table if exists roles add column if not exists created_by bigint;
alter table if exists roles add column if not exists updated_by bigint;
alter table if exists workspaces add column if not exists created_by bigint;
alter table if exists workspaces add column if not exists updated_by bigint;
alter table if exists workspace_members add column if not exists created_by bigint;
alter table if exists workspace_members add column if not exists updated_by bigint;
alter table if exists templates add column if not exists created_by bigint;
alter table if exists templates add column if not exists updated_by bigint;
alter table if exists template_endpoints add column if not exists created_by bigint;
alter table if exists template_endpoints add column if not exists updated_by bigint;
alter table if exists template_scenes add column if not exists created_by bigint;
alter table if exists template_scenes add column if not exists updated_by bigint;
alter table if exists conversations add column if not exists created_by bigint;
alter table if exists conversations add column if not exists updated_by bigint;
alter table if exists conversation_messages add column if not exists created_by bigint;
alter table if exists conversation_messages add column if not exists updated_by bigint;
alter table if exists attachments add column if not exists created_by bigint;
alter table if exists attachments add column if not exists updated_by bigint;
alter table if exists api_keys add column if not exists created_by bigint;
alter table if exists api_keys add column if not exists updated_by bigint;
alter table if exists mock_plans add column if not exists created_by bigint;
alter table if exists mock_plans add column if not exists updated_by bigint;
alter table if exists agent_runs add column if not exists created_by bigint;
alter table if exists agent_runs add column if not exists updated_by bigint;
alter table if exists agent_run_operations add column if not exists created_by bigint;
alter table if exists agent_run_operations add column if not exists updated_by bigint;
alter table if exists request_logs add column if not exists created_by bigint;
alter table if exists request_logs add column if not exists updated_by bigint;
alter table if exists audit_logs add column if not exists created_by bigint;
alter table if exists audit_logs add column if not exists updated_by bigint;
