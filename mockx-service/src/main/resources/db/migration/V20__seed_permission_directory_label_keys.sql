-- V20: seed the i18n label keys of the DIRECTORY nodes.
--
-- Background: the role editor now renders the permission tree as domain -> page -> action
-- (2026-12-10 business audit: authorization mental model is "which page of which domain can
-- do what", not 65 flat checkboxes). V19 backfilled page/action label keys and explicitly left
-- directories null because nothing rendered a domain label then. The domain header does now,
-- so the directory nodes get their keys here -- same discipline: keys are the i18n keys the
-- frontend dictionary already translates (en fallback = key itself, zh entries shipped).
-- Idempotent by unique code, same as V19.

update permissions set label_key = v.label_key, updated_at = localtimestamp
from (values
    ('platform',     'Platform'),
    ('server',       'Servers'),
    ('endpoint',     'Endpoints'),
    ('scene',        'Scenes'),
    ('request_log',  'Request logs'),
    ('audit',        'Audit logs'),
    ('conversation', 'AI conversations'),
    ('template',     'Templates'),
    ('api_key',      'API keys'),
    ('workspace',    'Workspaces'),
    ('user',         'Users'),
    ('role',         'Roles')
) as v(code, label_key)
where permissions.code = v.code and permissions.node_type = 'DIRECTORY';
