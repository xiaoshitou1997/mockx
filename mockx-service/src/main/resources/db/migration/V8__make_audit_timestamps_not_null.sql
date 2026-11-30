-- V8: make the audit timestamps NOT NULL on every business table.
-- Background: the team baseline requires mandatory columns to be NOT NULL in the database ("必填列 NOT NULL").
-- created_at/updated_at were nullable in V1, so a row could exist without an audit trail.
-- Backfill: rows without a timestamp are stamped with the transaction timestamp (localtimestamp, i.e. the
-- session time zone, which is the same time base the entity's LocalDateTime uses); no other column is
-- touched and no row is deleted.
-- Locking precautions: the backfill updates only the rows that are actually NULL, but the UPDATE still
-- takes row locks, and the NOT NULL tightening takes an ACCESS EXCLUSIVE lock. lock_timeout is set to
-- 5s so the migration fails fast instead of queueing behind a long-running transaction; a failed run can
-- simply be retried. The NOT NULL tightening follows the online path: a NOT VALID CHECK constraint is
-- added (catalog only), validated under a weak lock that does not block reads or writes, and the SET
-- NOT NULL then reuses that validated CHECK, which keeps PostgreSQL from scanning the table a second
-- time under the exclusive lock. The CHECK constraints are kept afterwards as the documented proof of
-- the invariant; they can be dropped later without changing the NOT NULL guarantee.
-- Expand-contract: the application always writes both timestamps (JPA auditing), so the constraint only
-- rejects rows that the application could never produce.

set local lock_timeout = '5s';

-- 1) Backfill the missing timestamps.
do $$
declare
    rec record;
    v_count bigint;
    v_total bigint := 0;
begin
    for rec in
        select * from (values
            ('servers'), ('endpoints'), ('scenes'), ('users'), ('roles'), ('permissions'),
            ('workspaces'), ('workspace_members'), ('templates'), ('template_endpoints'),
            ('template_scenes'), ('conversations'), ('conversation_messages'), ('attachments'),
            ('api_keys'), ('mock_plans'), ('agent_runs'), ('agent_run_operations'),
            ('request_logs'), ('audit_logs')
        ) as t(table_name)
    loop
        execute format('update %I set created_at = localtimestamp where created_at is null', rec.table_name);
        get diagnostics v_count = row_count;
        v_total := v_total + v_count;
        execute format('update %I set updated_at = localtimestamp where updated_at is null', rec.table_name);
        get diagnostics v_count = row_count;
        v_total := v_total + v_count;
        if v_total > 0 then
            raise notice 'V8: backfilled % audit timestamps in %', v_total, rec.table_name;
        end if;
        v_total := 0;
    end loop;
end $$;

-- 2) Tighten the columns to NOT NULL through the online path.
do $$
declare
    rec record;
    v_constraint text;
begin
    for rec in
        select * from (values
            ('servers'), ('endpoints'), ('scenes'), ('users'), ('roles'), ('permissions'),
            ('workspaces'), ('workspace_members'), ('templates'), ('template_endpoints'),
            ('template_scenes'), ('conversations'), ('conversation_messages'), ('attachments'),
            ('api_keys'), ('mock_plans'), ('agent_runs'), ('agent_run_operations'),
            ('request_logs'), ('audit_logs')
        ) as t(table_name)
    loop
        foreach v_constraint in array array['created_at', 'updated_at'] loop
            if not exists (
                select 1
                  from pg_constraint c
                  join pg_class tbl on tbl.oid = c.conrelid
                  join pg_namespace n on n.oid = tbl.relnamespace
                 where n.nspname = current_schema()
                   and tbl.relname = rec.table_name
                   and c.conname = 'ck_' || rec.table_name || '_' || v_constraint || '_not_null')
            then
                execute format('alter table %I add constraint %I check (%I is not null) not valid',
                               rec.table_name, 'ck_' || rec.table_name || '_' || v_constraint || '_not_null', v_constraint);
            end if;
            execute format('alter table %I validate constraint %I',
                           rec.table_name, 'ck_' || rec.table_name || '_' || v_constraint || '_not_null');
            execute format('alter table %I alter column %I set not null', rec.table_name, v_constraint);
        end loop;
        raise notice 'V8: created_at/updated_at are NOT NULL on %', rec.table_name;
    end loop;
end $$;
