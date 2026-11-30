-- V13: logical-delete flags for constraint-free business tables (Hibernate @SoftDelete, deleted boolean).
-- Tables with UNIQUE business keys (servers workspace+name, roles.name, users.username, api_keys.key_hash,
-- permissions.code) stay physical-delete: a soft-deleted row would keep occupying the unique slot and
-- block legitimate name/key reuse. request_logs stays physical: retention purge is a hard-delete contract.

alter table if exists endpoints add column if not exists deleted boolean not null default false;
alter table if exists scenes add column if not exists deleted boolean not null default false;
alter table if exists templates add column if not exists deleted boolean not null default false;
alter table if exists template_endpoints add column if not exists deleted boolean not null default false;
alter table if exists template_scenes add column if not exists deleted boolean not null default false;
alter table if exists conversations add column if not exists deleted boolean not null default false;
alter table if exists conversation_messages add column if not exists deleted boolean not null default false;
alter table if exists mock_plans add column if not exists deleted boolean not null default false;
alter table if exists agent_runs add column if not exists deleted boolean not null default false;
alter table if exists agent_run_operations add column if not exists deleted boolean not null default false;
alter table if exists attachments add column if not exists deleted boolean not null default false;
alter table if exists workspaces add column if not exists deleted boolean not null default false;
alter table if exists workspace_members add column if not exists deleted boolean not null default false;
