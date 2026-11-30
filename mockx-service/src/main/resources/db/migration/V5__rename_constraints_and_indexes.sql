-- V5: align the database object names with the naming formula
--      (index idx_{table}_{column}, unique constraint uk_{table}_{column},
--       foreign key fk_{table}_{referenced_table}, check constraint ck_{table}_{semantic}).
-- Background: V1 was exported from Hibernate, which emits anonymous CHECK constraints
-- ({table}_{column}_check) and auto-generated unique constraint names ({table}_{column}_key); two
-- audit indexes were named without the table name. The names are part of the operational surface
-- (support, monitoring, future migrations), so they are normalized here.
-- Safety: renaming is metadata-only (catalog update, no table rewrite, no data change). PostgreSQL
-- allows constraint and index renames inside a transaction, so the whole script is atomic; every
-- rename is guarded by an existence check, which makes the script safe to re-run.
-- Expand-contract: no column is added, dropped or rewritten here.

set local lock_timeout = '5s';

-- 1) Anonymous CHECK constraints -> ck_{table}_{semantic}
do $$
declare
    rec record;
begin
    for rec in
        select * from (values
            ('agent_run_operations', 'agent_run_operations_status_check', 'ck_agent_run_operations_status'),
            ('agent_runs', 'agent_runs_mode_check', 'ck_agent_runs_mode'),
            ('agent_runs', 'agent_runs_status_check', 'ck_agent_runs_status'),
            ('attachments', 'attachments_parse_status_check', 'ck_attachments_parse_status'),
            ('audit_logs', 'audit_logs_action_check', 'ck_audit_logs_action'),
            ('audit_logs', 'audit_logs_resource_type_check', 'ck_audit_logs_resource_type'),
            ('conversations', 'conversations_status_check', 'ck_conversations_status'),
            ('endpoints', 'endpoints_response_mode_check', 'ck_endpoints_response_mode'),
            ('permissions', 'permissions_code_check', 'ck_permissions_code'),
            ('request_logs', 'request_logs_protocol_check', 'ck_request_logs_protocol'),
            ('request_logs', 'request_logs_status_check', 'ck_request_logs_status'),
            ('servers', 'servers_environment_check', 'ck_servers_environment'),
            ('servers', 'servers_protocol_check', 'ck_servers_protocol'),
            ('servers', 'servers_status_check', 'ck_servers_status'),
            ('template_endpoints', 'template_endpoints_response_mode_check', 'ck_template_endpoints_response_mode'),
            ('templates', 'templates_protocol_check', 'ck_templates_protocol'),
            ('templates', 'templates_scope_check', 'ck_templates_scope'),
            ('users', 'users_status_check', 'ck_users_status'),
            ('workspace_members', 'workspace_members_role_check', 'ck_workspace_members_role')
        ) as t(table_name, old_name, new_name)
    loop
        if exists (
            select 1
              from pg_constraint c
              join pg_class tbl on tbl.oid = c.conrelid
              join pg_namespace n on n.oid = tbl.relnamespace
             where n.nspname = current_schema()
               and tbl.relname = rec.table_name
               and c.conname = rec.old_name)
        then
            execute format('alter table %I rename constraint %I to %I',
                           rec.table_name, rec.old_name, rec.new_name);
            raise notice 'V5: renamed constraint % -> %', rec.old_name, rec.new_name;
        end if;
    end loop;
end $$;

-- 2) Auto-named UNIQUE constraints -> uk_{table}_{column}
do $$
declare
    rec record;
begin
    for rec in
        select * from (values
            ('api_keys', 'api_keys_key_hash_key', 'uk_api_keys_key_hash'),
            ('permissions', 'permissions_code_key', 'uk_permissions_code'),
            ('roles', 'roles_name_key', 'uk_roles_name'),
            ('users', 'users_username_key', 'uk_users_username')
        ) as t(table_name, old_name, new_name)
    loop
        if exists (
            select 1
              from pg_constraint c
              join pg_class tbl on tbl.oid = c.conrelid
              join pg_namespace n on n.oid = tbl.relnamespace
             where n.nspname = current_schema()
               and tbl.relname = rec.table_name
               and c.conname = rec.old_name)
        then
            execute format('alter table %I rename constraint %I to %I',
                           rec.table_name, rec.old_name, rec.new_name);
            raise notice 'V5: renamed constraint % -> %', rec.old_name, rec.new_name;
        end if;
    end loop;
end $$;

-- 3) Audit indexes missing the table name -> idx_{table}_{column}
do $$
declare
    rec record;
begin
    for rec in
        select * from (values
            ('idx_audit_workspace_created', 'idx_audit_logs_workspace_id_created_at'),
            ('idx_audit_resource', 'idx_audit_logs_resource_type_resource_id')
        ) as t(old_name, new_name)
    loop
        if exists (
            select 1
              from pg_class c
              join pg_namespace n on n.oid = c.relnamespace
             where n.nspname = current_schema()
               and c.relname = rec.old_name
               and c.relkind = 'i')
        then
            execute format('alter index %I rename to %I', rec.old_name, rec.new_name);
            raise notice 'V5: renamed index % -> %', rec.old_name, rec.new_name;
        end if;
    end loop;
end $$;
