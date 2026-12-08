-- V19: seed the i18n label keys of the permission tree nodes.
--
-- Background: the frontend used to carry a hardcoded code->label-key map (PERMISSION_LABELS in
-- Roles.tsx) to render permission names - a "value->display name" mapping table the standards
-- ban. V11 filled label_key only for the routed page nodes; every ACTION node and the unrouted
-- page nodes stayed null, so the frontend had no data to label actions with and kept its own map.
--
-- This migration backfills label_key for the page nodes that lack one and for all action nodes.
-- The key values are exactly the i18n keys the frontend dictionary (mockx-web i18n.tsx) already
-- translates, so rendered text is unchanged and no new translation is introduced. Directories
-- stay null: nothing renders a directory as a label (navigation and the role editor both key on
-- page nodes).
--
-- Discipline: label_key is structural seed data, so it ships as a new migration (V11 checksum is
-- immutable); the update matches on the unique code, hence idempotent.

update permissions set label_key = v.label_key, updated_at = localtimestamp
from (values
    -- pages whose label_key was left null in V11 (platform:llm was removed by V18)
    ('platform:diameter_dict',   'View Diameter dictionary'),
    ('platform:script',          'View script languages'),
    ('server:detail',            'View server details'),
    ('server:manage',            'View all servers (cross-workspace)'),
    ('endpoint:page',            'Manage endpoints'),
    ('scene:page',               'Manage scenes'),
    ('workspace:page',           'View workspaces'),
    -- actions: one label per operation, keys shared where the wording is identical
    ('platform:dashboard:view_all',   'Admin dashboard'),
    ('platform:diameter_dict:manage', 'View Diameter dictionary'),
    ('server:list:create',            'Create servers'),
    ('server:list:import',            'Import servers'),
    ('server:detail:update',          'Edit servers'),
    ('server:detail:delete',          'Delete servers'),
    ('server:detail:start',           'Start/stop servers'),
    ('server:detail:stop',            'Start/stop servers'),
    ('server:detail:restart',         'Start/stop servers'),
    ('server:detail:clone',           'Clone servers'),
    ('server:detail:export',          'Export servers'),
    ('server:manage:view_all',        'View all servers (cross-workspace)'),
    ('conversation:list:create',      'Create conversations'),
    ('conversation:list:chat',        'Chat in conversations'),
    ('conversation:list:rename',      'Rename conversations'),
    ('conversation:list:archive',     'Archive conversations'),
    ('conversation:list:restore',     'Restore conversations'),
    ('conversation:list:delete',      'Delete conversations'),
    ('conversation:list:manage_plan', 'Execute mock plans'),
    ('template:list:create',          'Create templates'),
    ('template:list:instantiate',     'Instantiate templates'),
    ('template:list:import',          'Import templates'),
    ('template:list:delete',          'Delete templates'),
    ('api_key:list:create',           'Manage API keys'),
    ('api_key:list:revoke',           'Manage API keys'),
    ('user:list:create',              'Create users'),
    ('user:list:update',              'Edit users'),
    ('user:list:enable',              'Enable/disable users'),
    ('user:list:disable',             'Enable/disable users'),
    ('user:list:reset_password',      'Reset user passwords'),
    ('role:list:create',              'Create roles'),
    ('role:list:update',              'Edit role permissions'),
    ('role:list:delete',              'Delete roles'),
    ('endpoint:page:create',          'Manage endpoints'),
    ('endpoint:page:update',          'Manage endpoints'),
    ('endpoint:page:delete',          'Manage endpoints'),
    ('scene:page:create',             'Manage scenes'),
    ('scene:page:update',             'Manage scenes'),
    ('scene:page:delete',             'Manage scenes'),
    ('workspace:page:create',         'Create workspaces'),
    ('workspace:page:rename',         'Rename workspaces'),
    ('workspace:page:transfer',       'Transfer workspaces'),
    ('workspace:page:delete',         'Delete workspaces'),
    ('workspace:page:manage_members', 'Manage workspace members')
) as v(code, label_key)
where permissions.code = v.code;
