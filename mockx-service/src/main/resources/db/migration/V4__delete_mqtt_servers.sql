-- V4: purge the legacy MQTT mock scope (idempotent deletes).
-- Background: MQTT brokers left the mock scope in V2.8 (PRD 2.1). The purge used to run as an
-- ApplicationRunner that executed DML on every application start; schema/data changes must be
-- versioned instead, so the cleanup moves into this script and the startup runner is removed.
-- Safety: every statement is an idempotent DELETE, so re-running the script is a no-op.
-- Locking: the deletes take row locks on the affected rows only; lock_timeout is set to fail fast
-- instead of queueing behind a long-running transaction. The touched tables are small (mock
-- configuration data), so no online-DDL path is required.
-- Expand-contract: this script only removes data that the application no longer supports; it neither
-- drops nor rewrites any other row.

set local lock_timeout = '5s';

do $$
declare
    v_count bigint;
begin
    delete from template_scenes
     where template_endpoint_id in (
           select te.id
             from template_endpoints te
            where te.template_id in (select t.id from templates t where t.protocol = 'MQTT'));
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % template_scenes of MQTT templates', v_count;
    end if;

    delete from template_endpoints
     where template_id in (select t.id from templates t where t.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % template_endpoints of MQTT templates', v_count;
    end if;

    delete from templates where protocol = 'MQTT';
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % MQTT templates', v_count;
    end if;

    delete from scenes
     where endpoint_id in (
           select e.id from endpoints e
            where e.server_id in (select s.id from servers s where s.protocol = 'MQTT'));
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % scenes of MQTT servers', v_count;
    end if;

    delete from endpoints
     where server_id in (select s.id from servers s where s.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % endpoints of MQTT servers', v_count;
    end if;

    delete from request_logs
     where server_id in (select s.id from servers s where s.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % request_logs of MQTT servers', v_count;
    end if;

    delete from attachments
     where server_id in (select s.id from servers s where s.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % attachments of MQTT servers', v_count;
    end if;

    delete from agent_run_operations
     where agent_run_id in (
           select ar.id from agent_runs ar
            where ar.server_id in (select s.id from servers s where s.protocol = 'MQTT'));
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % agent_run_operations of MQTT servers', v_count;
    end if;

    delete from agent_runs
     where server_id in (select s.id from servers s where s.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % agent_runs of MQTT servers', v_count;
    end if;

    delete from conversation_messages
     where server_id in (select s.id from servers s where s.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % conversation_messages of MQTT servers', v_count;
    end if;

    delete from conversations
     where server_id in (select s.id from servers s where s.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % conversations of MQTT servers', v_count;
    end if;

    delete from mock_plans
     where server_id in (select s.id from servers s where s.protocol = 'MQTT');
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % mock_plans of MQTT servers', v_count;
    end if;

    delete from servers where protocol = 'MQTT';
    get diagnostics v_count = row_count;
    if v_count > 0 then
        raise notice 'V4: deleted % MQTT servers', v_count;
    end if;
end $$;
