-- V10: add the indexes backing the predicates used by the repository queries.
-- Background: the team baseline requires the indexes to be checked whenever a query is added or changed
-- ("新增或修改查询时核对索引"). V1 only carried the two audit indexes and the workspace/name unique
-- index, so most foreign-key style predicates were served by sequential scans.
-- The list covers every predicate column used by an existing repository method: the foreign key columns
-- (endpoints.server_id, scenes.endpoint_id, conversation_messages.conversation_id, ...), the scope
-- columns of the dashboard and log queries (servers.workspace_id/status, request_logs.created_at and
-- .workspace_id) and the ownership columns (users.role, workspace_members.user_id, api_keys.user_id).
-- Online path: this script uses plain CREATE INDEX IF NOT EXISTS, i.e. the index build takes a SHARE
-- lock that blocks writes on the table for the duration of the build. That is acceptable for the
-- configuration tables, but request_logs grows with the traffic: on an installation that already holds
-- millions of request log rows, the two request_logs indexes must be built with
-- "CREATE INDEX CONCURRENTLY" in a script that runs outside a transaction block (Flyway script
-- configuration executeInTransaction=false), because CONCURRENTLY cannot run inside a transaction.
-- The names follow the naming formula idx_{table}_{column}.

create index if not exists idx_servers_workspace_id on servers (workspace_id);
create index if not exists idx_servers_status on servers (status);
create index if not exists idx_servers_user_id on servers (user_id);

create index if not exists idx_endpoints_server_id on endpoints (server_id);

create index if not exists idx_scenes_endpoint_id on scenes (endpoint_id);

create index if not exists idx_request_logs_server_id on request_logs (server_id);
create index if not exists idx_request_logs_endpoint_id on request_logs (endpoint_id);
create index if not exists idx_request_logs_created_at on request_logs (created_at);
create index if not exists idx_request_logs_workspace_id on request_logs (workspace_id);

create index if not exists idx_conversations_user_id on conversations (user_id);
create index if not exists idx_conversations_server_id on conversations (server_id);
create index if not exists idx_conversations_endpoint_id on conversations (endpoint_id);

create index if not exists idx_conversation_messages_conversation_id on conversation_messages (conversation_id);

create index if not exists idx_agent_runs_conversation_id on agent_runs (conversation_id);
create index if not exists idx_agent_runs_server_id on agent_runs (server_id);

create index if not exists idx_agent_run_operations_agent_run_id on agent_run_operations (agent_run_id);

create index if not exists idx_mock_plans_conversation_id on mock_plans (conversation_id);

create index if not exists idx_attachments_server_id on attachments (server_id);
create index if not exists idx_attachments_user_id on attachments (user_id);
create index if not exists idx_attachments_conversation_id on attachments (conversation_id);
create index if not exists idx_attachments_message_id on attachments (message_id);

create index if not exists idx_api_keys_user_id on api_keys (user_id);

create index if not exists idx_templates_workspace_id_scope on templates (workspace_id, scope);
create index if not exists idx_templates_scope on templates (scope);
create index if not exists idx_templates_user_id on templates (user_id);

create index if not exists idx_template_endpoints_template_id on template_endpoints (template_id);

create index if not exists idx_template_scenes_template_endpoint_id on template_scenes (template_endpoint_id);

create index if not exists idx_workspaces_user_id on workspaces (user_id);

create index if not exists idx_workspace_members_user_id on workspace_members (user_id);
create index if not exists idx_workspace_members_workspace_id on workspace_members (workspace_id);

create index if not exists idx_users_role on users (role);
