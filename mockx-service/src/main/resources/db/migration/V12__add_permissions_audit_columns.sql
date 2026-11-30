-- V12: permissions audit actor columns and foreign-key naming alignment
-- permissions extends BaseEntity in the entity layer, so created_by/updated_by must exist
-- for ddl-auto=validate on a Flyway-built database (V3 covered the other 19 business tables).
-- FK names follow fk_{table}_{referenced_table}: the referenced tables are permissions/roles (plural).

alter table if exists permissions add column if not exists created_by bigint;
alter table if exists permissions add column if not exists updated_by bigint;

do $$
begin
    if exists (select 1 from pg_constraint c
               join pg_class t on t.oid = c.conrelid
               join pg_namespace n on n.oid = t.relnamespace
               where n.nspname = current_schema() and t.relname = 'role_permissions'
                 and c.conname = 'fk_role_permissions_permission')
        and not exists (select 1 from pg_constraint c
               join pg_class t on t.oid = c.conrelid
               join pg_namespace n on n.oid = t.relnamespace
               where n.nspname = current_schema() and t.relname = 'role_permissions'
                 and c.conname = 'fk_role_permissions_permissions') then
        alter table role_permissions rename constraint fk_role_permissions_permission to fk_role_permissions_permissions;
    end if;

    if exists (select 1 from pg_constraint c
               join pg_class t on t.oid = c.conrelid
               join pg_namespace n on n.oid = t.relnamespace
               where n.nspname = current_schema() and t.relname = 'role_permissions'
                 and c.conname = 'fk_role_permissions_role')
        and not exists (select 1 from pg_constraint c
               join pg_class t on t.oid = c.conrelid
               join pg_namespace n on n.oid = t.relnamespace
               where n.nspname = current_schema() and t.relname = 'role_permissions'
                 and c.conname = 'fk_role_permissions_roles') then
        alter table role_permissions rename constraint fk_role_permissions_role to fk_role_permissions_roles;
    end if;

    if exists (select 1 from pg_constraint c
               join pg_class t on t.oid = c.conrelid
               join pg_namespace n on n.oid = t.relnamespace
               where n.nspname = current_schema() and t.relname = 'users'
                 and c.conname = 'fk_users_role')
        and not exists (select 1 from pg_constraint c
               join pg_class t on t.oid = c.conrelid
               join pg_namespace n on n.oid = t.relnamespace
               where n.nspname = current_schema() and t.relname = 'users'
                 and c.conname = 'fk_users_roles') then
        alter table users rename constraint fk_users_role to fk_users_roles;
    end if;
end $$;
