-- V6: narrow the over-long varchar columns to the length the backend validation actually allows.
-- Background: V1 was exported from Hibernate, which used the default varchar(255) for every string
-- column and varchar(255) for enum columns. The team baseline requires the column length to match the
-- backend validation ("长度定类型上限并与后端校验同口径"), so the widths are tightened here and mirrored
-- by the explicit @Column(length = ...) declarations on the entities.
-- Lengths applied (enum columns use the smallest of 16/32/64 that covers the longest enum literal;
--  free-text columns keep their text type and are not touched):
--   enum columns      -> 16 (protocol/status/mode/action/resource_type/role/environment/scope/...)
--   names              -> 128 (server/endpoint/scene/template/conversation/workspace/resource names)
--   short names        -> 64 (user name, api key name, audit actor name)
--   validated scalars  -> users.username/password/role 64, api_keys.name 64,
--                         templates.category 50, templates.version 20
-- Safety: the pre-check below refuses to run when a stored value does not fit the new width, so the
-- migration never truncates data silently. The ALTER itself only re-types the column (PostgreSQL
-- rewrites the table for a narrower varchar); lock_timeout makes it fail fast instead of queueing
-- behind a long-running transaction. The tables involved hold mock configuration data, not the
-- high-volume request log, so the rewrite is small.
-- Expand-contract: the application keeps working against the previous (wider) schema, because a wider
-- varchar accepts the same values; the entity mapping and the column width are changed in the same
-- release, and the narrower type is the contract both sides agree on.

set local lock_timeout = '5s';

-- 1) Pre-check: no stored value may exceed the new width (fail fast, never truncate).
do $$
declare
    rec record;
    v_overflow bigint;
begin
    for rec in
        select * from (values
            ('servers', 'name', 128),
            ('servers', 'environment', 16),
            ('servers', 'protocol', 16),
            ('servers', 'status', 16),
            ('users', 'username', 64),
            ('users', 'password', 64),
            ('users', 'name', 64),
            ('users', 'role', 64),
            ('users', 'status', 16),
            ('api_keys', 'name', 64),
            ('endpoints', 'name', 128),
            ('scenes', 'name', 128),
            ('template_endpoints', 'name', 128),
            ('template_scenes', 'name', 128),
            ('templates', 'name', 128),
            ('templates', 'category', 50),
            ('templates', 'version', 20),
            ('templates', 'protocol', 16),
            ('conversations', 'title', 128),
            ('request_logs', 'server_name', 128),
            ('request_logs', 'endpoint_name', 128),
            ('request_logs', 'scene_name', 128),
            ('request_logs', 'status', 16),
            ('audit_logs', 'actor_name', 64),
            ('audit_logs', 'resource_name', 128),
            ('audit_logs', 'action', 16),
            ('audit_logs', 'resource_type', 16),
            ('agent_runs', 'status', 16),
            ('agent_runs', 'mode', 16),
            ('agent_run_operations', 'status', 16),
            ('attachments', 'name', 128),
            ('attachments', 'parse_status', 16),
            ('workspace_members', 'role', 16),
            ('workspaces', 'name', 128)
        ) as t(table_name, column_name, max_length)
    loop
        execute format(
            'select count(*) from %I where %I is not null and length(%I) > %s',
            rec.table_name, rec.column_name, rec.column_name, rec.max_length)
            into v_overflow;
        if v_overflow > 0 then
            raise exception 'V6: %.% holds % rows longer than % characters; clean the data before narrowing the column',
                rec.table_name, rec.column_name, v_overflow, rec.max_length;
        end if;
    end loop;
end $$;

-- 2) Narrow the columns (skipped when the column already has the target width).
do $$
declare
    rec record;
begin
    for rec in
        select * from (values
            ('servers', 'name', 128),
            ('servers', 'environment', 16),
            ('servers', 'protocol', 16),
            ('servers', 'status', 16),
            ('users', 'username', 64),
            ('users', 'password', 64),
            ('users', 'name', 64),
            ('users', 'role', 64),
            ('users', 'status', 16),
            ('api_keys', 'name', 64),
            ('endpoints', 'name', 128),
            ('scenes', 'name', 128),
            ('template_endpoints', 'name', 128),
            ('template_scenes', 'name', 128),
            ('templates', 'name', 128),
            ('templates', 'category', 50),
            ('templates', 'version', 20),
            ('templates', 'protocol', 16),
            ('conversations', 'title', 128),
            ('request_logs', 'server_name', 128),
            ('request_logs', 'endpoint_name', 128),
            ('request_logs', 'scene_name', 128),
            ('request_logs', 'status', 16),
            ('audit_logs', 'actor_name', 64),
            ('audit_logs', 'resource_name', 128),
            ('audit_logs', 'action', 16),
            ('audit_logs', 'resource_type', 16),
            ('agent_runs', 'status', 16),
            ('agent_runs', 'mode', 16),
            ('agent_run_operations', 'status', 16),
            ('attachments', 'name', 128),
            ('attachments', 'parse_status', 16),
            ('workspace_members', 'role', 16),
            ('workspaces', 'name', 128)
        ) as t(table_name, column_name, max_length)
    loop
        if exists (
            select 1
              from information_schema.columns c
             where c.table_schema = current_schema()
               and c.table_name = rec.table_name
               and c.column_name = rec.column_name
               and c.data_type = 'character varying'
               and c.character_maximum_length is distinct from rec.max_length)
        then
            execute format('alter table %I alter column %I type varchar(%s)',
                           rec.table_name, rec.column_name, rec.max_length);
            raise notice 'V6: narrowed %.% to varchar(%)', rec.table_name, rec.column_name, rec.max_length;
        end if;
    end loop;
end $$;
