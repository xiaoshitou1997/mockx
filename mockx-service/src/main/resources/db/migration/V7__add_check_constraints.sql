-- V7: add the missing database-level CHECK constraints for the closed value domains.
-- Background: the team baseline requires the database to be the last line of defence for closed
-- domains ("库层约束逐字段落位"). Three domains had no CHECK constraint at all:
--   servers.port                    -> 1..65535 (matches the backend @Min/@Max validation)
--   templates.source                -> BUILTIN / IMPORTED / SERVER
--   conversation_messages.role      -> user / assistant / tool / system
-- The role literals are the lowercase ones the application writes today (the service layer sets
-- "user"/"assistant"/"tool"/"system"); migrating the column to a Java enum that stores uppercase
-- literals is a separate change and must keep the persisted literals and the CHECK in sync.
-- Safety: the constraints are added NOT VALID, so existing rows are not scanned and no data is
-- rewritten; new and updated rows are checked immediately. The validation step below is executed
-- only when the stored data already satisfies the domain, otherwise the constraint stays NOT VALID
-- and a NOTICE reports the offending rows for the operator. lock_timeout makes the lock acquisition
-- fail fast instead of queueing.
-- Expand-contract: the constraints only reject values the application never writes, so the running
-- application stays compatible with the previous schema.

set local lock_timeout = '5s';

-- 1) servers.port between 1 and 65535
do $$
begin
    if not exists (
        select 1 from pg_constraint c
          join pg_class tbl on tbl.oid = c.conrelid
          join pg_namespace n on n.oid = tbl.relnamespace
         where n.nspname = current_schema() and tbl.relname = 'servers' and c.conname = 'ck_servers_port')
    then
        execute 'alter table servers add constraint ck_servers_port check (port between 1 and 65535) not valid';
        raise notice 'V7: added constraint ck_servers_port (not valid)';
    end if;
    if not exists (select 1 from servers where port < 1 or port > 65535) then
        execute 'alter table servers validate constraint ck_servers_port';
    else
        raise notice 'V7: servers.port has out-of-range values, ck_servers_port stays NOT VALID';
    end if;
end $$;

-- 2) templates.source in ('BUILTIN','IMPORTED','SERVER')
do $$
begin
    if not exists (
        select 1 from pg_constraint c
          join pg_class tbl on tbl.oid = c.conrelid
          join pg_namespace n on n.oid = tbl.relnamespace
         where n.nspname = current_schema() and tbl.relname = 'templates' and c.conname = 'ck_templates_source')
    then
        execute 'alter table templates add constraint ck_templates_source '
                || 'check (source in (''BUILTIN'',''IMPORTED'',''SERVER'')) not valid';
        raise notice 'V7: added constraint ck_templates_source (not valid)';
    end if;
    if not exists (select 1 from templates where source not in ('BUILTIN', 'IMPORTED', 'SERVER')) then
        execute 'alter table templates validate constraint ck_templates_source';
    else
        raise notice 'V7: templates.source has unknown values, ck_templates_source stays NOT VALID';
    end if;
end $$;

-- 3) conversation_messages.role in ('user','assistant','tool','system')
do $$
begin
    if not exists (
        select 1 from pg_constraint c
          join pg_class tbl on tbl.oid = c.conrelid
          join pg_namespace n on n.oid = tbl.relnamespace
         where n.nspname = current_schema() and tbl.relname = 'conversation_messages'
           and c.conname = 'ck_conversation_messages_role')
    then
        execute 'alter table conversation_messages add constraint ck_conversation_messages_role '
                || 'check (role in (''user'',''assistant'',''tool'',''system'')) not valid';
        raise notice 'V7: added constraint ck_conversation_messages_role (not valid)';
    end if;
    if not exists (select 1 from conversation_messages
                    where role not in ('user', 'assistant', 'tool', 'system')) then
        execute 'alter table conversation_messages validate constraint ck_conversation_messages_role';
    else
        raise notice 'V7: conversation_messages.role has unknown values, ck_conversation_messages_role stays NOT VALID';
    end if;
end $$;
