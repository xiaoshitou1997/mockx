-- V11: versioned seed data for the permission tree and the two built-in roles.
--
-- Background: permission points and built-in roles are structural definitions. They ship with the code and are
-- seeded idempotently by a migration script ("权限点、菜单等结构定义是版本化种子数据…迁移脚本幂等 upsert"),
-- they are never managed at runtime. No account row is written here.
--
-- The permission points form a tree:
--   directory (domain)  ->  page (one read permission per page, the menu entries)  ->  operation (one point per write operation)
-- The code is the stable contract identifier shared by the backend annotation
-- (@PreAuthorize("hasAuthority('server:detail:update')")) and the frontend gate (can("server:detail:update")).
-- The tree replaces the former flat underscore codes (USER_VIEW, SERVER_CREATE, ...): a page node carries the
-- read permission of that page, an operation node exactly one write operation, so revoking one point affects
-- exactly one operation and adding an endpoint means adding one seed leaf.
--
-- Ordering: the directory order is the menu order of the console (platform, server, request_log, audit,
-- conversation, template, api_key, user, role, endpoint, scene, workspace).
--
-- Upserts: every statement is an idempotent upsert - "on conflict do nothing" for the permission points and the
-- role grants, "on conflict do update" for the built-in roles. The legacy flat codes are removed together with
-- their grants: they are structural seed data replaced by the tree, not user data.
--
-- Locking: the script takes a short lock timeout and runs inside one transaction; the permissions table is small.

set local lock_timeout = '5s';

-- 1) Tree columns of the permission points.
alter table permissions add column if not exists parent_code varchar(64);
alter table permissions add column if not exists node_type varchar(16);
alter table permissions add column if not exists sort_order integer not null default 0;
alter table permissions add column if not exists route_path varchar(128);
alter table permissions add column if not exists label_key varchar(128);
alter table permissions add column if not exists icon_key varchar(64);

-- 2) The code domain: up to four colon-separated segments (domain:page:operation and the reserved
--    domain:page:action form used by the other trees of the platform).
alter table permissions drop constraint if exists ck_permissions_code;
alter table permissions drop constraint if exists permissions_code_check;
alter table permissions add constraint ck_permissions_code_format
    check (code ~ '^[A-Za-z0-9_]+(:[A-Za-z0-9_]+){0,3}$');
alter table permissions add constraint ck_permissions_node_type
    check (node_type in ('DIRECTORY', 'PAGE', 'ACTION'));

-- 3) Drop the grants of the legacy flat codes and the codes themselves.
delete from role_permissions where permission_id in (select id from permissions where code ~ '_');
delete from permissions where code ~ '_';

-- 4) Seed the permission tree.
insert into permissions (code, parent_code, node_type, sort_order, route_path, label_key, icon_key, created_at, updated_at)
select n.code, n.parent_code, n.node_type, n.sort_order, n.route_path, n.label_key, n.icon_key,
       localtimestamp, localtimestamp
  from (values
      -- domain directories
      ('platform',            null,                    'DIRECTORY', 1,  null,         null,                 null),
      ('server',              null,                    'DIRECTORY', 2,  null,         null,                 null),
      ('request_log',         null,                    'DIRECTORY', 3,  null,         null,                 null),
      ('audit',               null,                    'DIRECTORY', 4,  null,         null,                 null),
      ('conversation',        null,                    'DIRECTORY', 5,  null,         null,                 null),
      ('template',            null,                    'DIRECTORY', 6,  null,         null,                 null),
      ('api_key',             null,                    'DIRECTORY', 7,  null,         null,                 null),
      ('user',                null,                    'DIRECTORY', 8,  null,         null,                 null),
      ('role',                null,                    'DIRECTORY', 9,  null,         null,                 null),
      ('endpoint',            null,                    'DIRECTORY', 10, null,         null,                 null),
      ('scene',               null,                    'DIRECTORY', 11, null,         null,                 null),
      ('workspace',           null,                    'DIRECTORY', 12, null,         null,                 null),
      -- pages (one read permission per page; the menu entries are the pages with a route)
      ('platform:dashboard',        'platform',     'PAGE', 1, '/dashboard',    'Dashboard',    'dashboard'),
      ('platform:diameter_dict',    'platform',     'PAGE', 2, null,             null,           null),
      ('platform:script',           'platform',     'PAGE', 3, null,             null,           null),
      ('platform:llm',              'platform',     'PAGE', 4, null,             null,           null),
      ('server:list',               'server',       'PAGE', 1, '/servers',      'Servers',      'servers'),
      ('server:detail',             'server',       'PAGE', 2, null,             null,           null),
      ('server:manage',             'server',       'PAGE', 3, null,             null,           null),
      ('request_log:list',          'request_log',  'PAGE', 1, '/requests',     'Request logs', 'request-logs'),
      ('audit:list',                'audit',        'PAGE', 1, '/audit',        'Audit logs',   'audit-logs'),
      ('conversation:list',         'conversation', 'PAGE', 1, '/conversations','Conversations','conversations'),
      ('template:list',             'template',     'PAGE', 1, '/templates',    'Templates',    'templates'),
      ('api_key:list',              'api_key',      'PAGE', 1, '/keys',         'API keys',     'api-keys'),
      ('user:list',                 'user',         'PAGE', 1, '/users',        'Users',        'users'),
      ('role:list',                 'role',         'PAGE', 1, '/roles',        'Roles',        'roles'),
      ('endpoint:page',             'endpoint',     'PAGE', 1, null,             null,           null),
      ('scene:page',                'scene',        'PAGE', 1, null,             null,           null),
      ('workspace:page',            'workspace',    'PAGE', 1, null,             null,           null),
      -- operations (one point per write operation)
      ('platform:dashboard:view_all',      'platform:dashboard',    'ACTION', 1, null, null, null),
      ('platform:diameter_dict:manage',    'platform:diameter_dict','ACTION', 1, null, null, null),
      ('server:list:create',               'server:list',           'ACTION', 1, null, null, null),
      ('server:list:import',               'server:list',           'ACTION', 2, null, null, null),
      ('server:detail:update',             'server:detail',         'ACTION', 1, null, null, null),
      ('server:detail:delete',             'server:detail',         'ACTION', 2, null, null, null),
      ('server:detail:start',              'server:detail',         'ACTION', 3, null, null, null),
      ('server:detail:stop',               'server:detail',         'ACTION', 4, null, null, null),
      ('server:detail:restart',            'server:detail',         'ACTION', 5, null, null, null),
      ('server:detail:clone',              'server:detail',         'ACTION', 6, null, null, null),
      ('server:detail:export',             'server:detail',         'ACTION', 7, null, null, null),
      ('server:manage:view_all',           'server:manage',         'ACTION', 1, null, null, null),
      ('conversation:list:create',         'conversation:list',      'ACTION', 1, null, null, null),
      ('conversation:list:chat',           'conversation:list',      'ACTION', 2, null, null, null),
      ('conversation:list:rename',         'conversation:list',      'ACTION', 3, null, null, null),
      ('conversation:list:archive',        'conversation:list',      'ACTION', 4, null, null, null),
      ('conversation:list:restore',        'conversation:list',      'ACTION', 5, null, null, null),
      ('conversation:list:delete',         'conversation:list',      'ACTION', 6, null, null, null),
      ('conversation:list:manage_plan',    'conversation:list',      'ACTION', 7, null, null, null),
      ('template:list:create',             'template:list',          'ACTION', 1, null, null, null),
      ('template:list:instantiate',        'template:list',          'ACTION', 2, null, null, null),
      ('template:list:import',             'template:list',          'ACTION', 3, null, null, null),
      ('template:list:delete',             'template:list',          'ACTION', 4, null, null, null),
      ('api_key:list:create',              'api_key:list',           'ACTION', 1, null, null, null),
      ('api_key:list:revoke',              'api_key:list',           'ACTION', 2, null, null, null),
      ('user:list:create',                 'user:list',              'ACTION', 1, null, null, null),
      ('user:list:update',                 'user:list',              'ACTION', 2, null, null, null),
      ('user:list:enable',                 'user:list',              'ACTION', 3, null, null, null),
      ('user:list:disable',                'user:list',              'ACTION', 4, null, null, null),
      ('user:list:reset_password',         'user:list',              'ACTION', 5, null, null, null),
      ('role:list:create',                 'role:list',              'ACTION', 1, null, null, null),
      ('role:list:update',                 'role:list',              'ACTION', 2, null, null, null),
      ('role:list:delete',                 'role:list',              'ACTION', 3, null, null, null),
      ('endpoint:page:create',             'endpoint:page',          'ACTION', 1, null, null, null),
      ('endpoint:page:update',             'endpoint:page',          'ACTION', 2, null, null, null),
      ('endpoint:page:delete',             'endpoint:page',          'ACTION', 3, null, null, null),
      ('scene:page:create',                'scene:page',             'ACTION', 1, null, null, null),
      ('scene:page:update',                'scene:page',             'ACTION', 2, null, null, null),
      ('scene:page:delete',                'scene:page',             'ACTION', 3, null, null, null),
      ('workspace:page:create',            'workspace:page',         'ACTION', 1, null, null, null),
      ('workspace:page:rename',            'workspace:page',         'ACTION', 2, null, null, null),
      ('workspace:page:transfer',          'workspace:page',         'ACTION', 3, null, null, null),
      ('workspace:page:delete',            'workspace:page',         'ACTION', 4, null, null, null),
      ('workspace:page:manage_members',    'workspace:page',         'ACTION', 5, null, null, null)
  ) as n(code, parent_code, node_type, sort_order, route_path, label_key, icon_key)
on conflict (code) do update
   set parent_code = excluded.parent_code,
       node_type = excluded.node_type,
       sort_order = excluded.sort_order,
       route_path = excluded.route_path,
       label_key = excluded.label_key,
       icon_key = excluded.icon_key,
       updated_at = localtimestamp;

-- 5) The built-in roles (system roles, locked in the application).
insert into roles (name, description, is_system, created_at, updated_at)
values ('ADMIN', 'System administrator (operations management, business config read-only)', true, localtimestamp, localtimestamp),
       ('USER',  'Regular user (manages own servers/endpoints/scenes)', true, localtimestamp, localtimestamp)
on conflict (name) do update
   set description = excluded.description,
       is_system = excluded.is_system,
       updated_at = localtimestamp;

-- 6) Role grants.
-- ADMIN is a pure administration role (ruling of 2026-09-20): operations management plus read-only browsing of
-- the platform-wide business configuration, without any business write permission.
insert into role_permissions (permission_id, role_id)
select p.id, r.id from permissions p join roles r on r.name = 'ADMIN'
 where p.code in ('user:list', 'user:list:create', 'user:list:update', 'user:list:enable', 'user:list:disable',
                  'user:list:reset_password',
                  'role:list', 'role:list:create', 'role:list:update', 'role:list:delete',
                  'platform:dashboard', 'platform:dashboard:view_all',
                  'server:manage:view_all',
                  'server:list', 'server:detail',
                  'template:list',
                  'request_log:list', 'audit:list',
                  'platform:diameter_dict', 'platform:diameter_dict:manage',
                  'platform:script')
on conflict do nothing;

-- USER manages its own servers, endpoints, scenes, workspaces, conversations and templates.
insert into role_permissions (permission_id, role_id)
select p.id, r.id from permissions p join roles r on r.name = 'USER'
 where p.code in ('server:list', 'server:detail', 'server:list:create', 'server:list:import',
                  'server:detail:update', 'server:detail:delete', 'server:detail:start', 'server:detail:stop',
                  'server:detail:restart', 'server:detail:clone', 'server:detail:export',
                  'endpoint:page', 'endpoint:page:create', 'endpoint:page:update', 'endpoint:page:delete',
                  'scene:page', 'scene:page:create', 'scene:page:update', 'scene:page:delete',
                  'workspace:page', 'workspace:page:create', 'workspace:page:rename', 'workspace:page:transfer',
                  'workspace:page:delete', 'workspace:page:manage_members',
                  'conversation:list', 'conversation:list:create', 'conversation:list:chat',
                  'conversation:list:rename', 'conversation:list:archive', 'conversation:list:restore',
                  'conversation:list:delete', 'conversation:list:manage_plan',
                  'template:list', 'template:list:instantiate', 'template:list:import', 'template:list:delete',
                  'request_log:list', 'audit:list',
                  'api_key:list', 'api_key:list:create', 'api_key:list:revoke',
                  'platform:dashboard', 'platform:script', 'platform:llm',
                  'platform:diameter_dict', 'platform:diameter_dict:manage')
on conflict do nothing;
