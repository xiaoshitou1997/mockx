-- V14: absolute-instant columns move from timestamp(6) to timestamptz(6) (audit fields + agent operation times).
-- Existing wall-clock values were written in the application JVM's default zone; the USING cast interprets
-- them in the database session TimeZone, so run this migration with the DB session zone equal to the zone
-- the app historically ran in (deployment pins both to the same zone; see docs/migrations.md).

alter table agent_run_operations alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table agent_run_operations alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table agent_run_operations alter column started_at type timestamptz(6) using started_at at time zone current_setting('TimeZone');
alter table agent_run_operations alter column completed_at type timestamptz(6) using completed_at at time zone current_setting('TimeZone');
alter table agent_runs alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table agent_runs alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table api_keys alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table api_keys alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table attachments alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table attachments alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table audit_logs alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table audit_logs alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table conversation_messages alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table conversation_messages alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table conversations alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table conversations alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table endpoints alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table endpoints alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table mock_plans alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table mock_plans alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table permissions alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table permissions alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table request_logs alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table request_logs alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table roles alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table roles alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table scenes alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table scenes alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table servers alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table servers alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table template_endpoints alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table template_endpoints alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table template_scenes alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table template_scenes alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table templates alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table templates alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table users alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table users alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table workspace_members alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table workspace_members alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');
alter table workspaces alter column created_at type timestamptz(6) using created_at at time zone current_setting('TimeZone');
alter table workspaces alter column updated_at type timestamptz(6) using updated_at at time zone current_setting('TimeZone');