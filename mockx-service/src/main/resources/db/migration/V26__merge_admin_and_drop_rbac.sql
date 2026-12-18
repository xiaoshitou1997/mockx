-- V26（R1'）：合表改向 + RBAC 引擎退役
-- 1) administrators 并入 users（role 沿用 SUPER/OPS/AUDITOR）；2) users.role 收敛四值枚举；
-- 3) RBAC 三表退役（roles/permissions/role_permissions）——授权模型改为「登录即全功能（配额内），
--    平台管理面由 role ∈ SUPER/OPS/AUDITOR 守卫」。

-- users.role → roles(name) 外键先摘除（V9 引入、V12 更名 fk_users_role→fk_users_roles）：
-- SUPER 行插入 users 时外键校验找不到 roles.name='SUPER' 会失败；且后续 drop roles 也依赖此步。
alter table users drop constraint if exists fk_users_roles;
alter table users drop constraint if exists fk_users_role;

-- 管理员并入业务用户表（按用户名幂等；密码哈希随行搬迁）
insert into users (username, password, name, role, status, created_at, updated_at)
select a.username, a.password, a.name, a.role, 'ENABLED', localtimestamp, localtimestamp
  from administrators a
 where not exists (select 1 from users u where u.username = a.username);

-- 退役前清残留：自定义角色名（RBAC 时代 test 残留）回收为 USER
update users set role = 'USER', updated_at = localtimestamp
 where role not in ('USER', 'SUPER', 'OPS', 'AUDITOR');

alter table users add constraint users_role_check check (role in ('USER', 'SUPER', 'OPS', 'AUDITOR'));

-- V9 引入、V12 更名（fk_users_role → fk_users_roles）的 users.role → roles(name) 外键先摘除，
-- 否则 drop table roles 会因依赖关系失败。

drop table role_permissions;
drop table roles;
drop table permissions;
drop table administrators;
