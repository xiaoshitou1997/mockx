-- V23: 用户面菜单分组化 + 平台治理权限点收口（M1 批次，2026-12-18）
-- 1) 新增 4 个菜单分组目录；2) 业务页面重挂到分组下；
-- 3) 删除用户面治理页（user:*、role:*）与被清空的域目录——治理唯一入口收敛到 /admin-api；
-- 权限点 code 不变（授权语义不动），仅目录结构（parent_code）调整。
-- 顺序：清 role_permissions 关联行 → 删 ACTION → 删 PAGE → 删 DIRECTORY。

insert into permissions (code, parent_code, node_type, sort_order, route_path, label_key, icon_key, created_at, updated_at)
select n.code, n.parent_code, n.node_type, n.sort_order, n.route_path, n.label_key, n.icon_key,
       localtimestamp, localtimestamp
  from (values
      ('nav_overview', null, 'DIRECTORY', 1, null, 'NavOverview', null),
      ('nav_business', null, 'DIRECTORY', 2, null, 'NavBusiness', null),
      ('nav_observe',  null, 'DIRECTORY', 3, null, 'NavObserve',  null),
      ('nav_collab',   null, 'DIRECTORY', 4, null, 'NavCollab',   null)
    ) as n(code, parent_code, node_type, sort_order, route_path, label_key, icon_key);

-- 页面重挂到分组目录（ACTION 节点挂在 PAGE 下，随 PAGE 走，不改）
update permissions set parent_code = 'nav_overview', updated_at = localtimestamp
 where code in ('platform:dashboard', 'platform:diameter_dict', 'platform:script');
update permissions set parent_code = 'nav_business', updated_at = localtimestamp
 where code in ('server:list', 'server:detail', 'template:list', 'conversation:list');
update permissions set parent_code = 'nav_observe', updated_at = localtimestamp
 where code in ('request_log:list', 'audit:list');
update permissions set parent_code = 'nav_collab', updated_at = localtimestamp
 where code in ('api_key:list');

-- 治理权限点收口：先清角色授权关联行，再删节点（ACTION → PAGE → DIRECTORY）
delete from role_permissions where permission_id in (
    select id from permissions where code in (
        'user:list:create', 'user:list:update', 'user:list:enable', 'user:list:disable', 'user:list:reset_password',
        'role:list:create', 'role:list:update', 'role:list:delete'
    ));
delete from permissions where code in (
    'user:list:create', 'user:list:update', 'user:list:enable', 'user:list:disable', 'user:list:reset_password',
    'role:list:create', 'role:list:update', 'role:list:delete');

delete from role_permissions where permission_id in (
    select id from permissions where code in ('user:list', 'role:list'));
delete from permissions where code in ('user:list', 'role:list');

delete from role_permissions where permission_id in (
    select id from permissions where code in (
        'platform', 'server', 'request_log', 'audit', 'conversation', 'template', 'api_key', 'user', 'role'));
delete from permissions where code in (
    'platform', 'server', 'request_log', 'audit', 'conversation', 'template', 'api_key', 'user', 'role');
