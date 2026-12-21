-- 自助注册 + 系统设置（2026-12-20 平台设计 D2 批）：
-- 1) system_settings 表：运行时可变配置单一事实源（DB 行为准，无行回落 mockx.app.* 初始缺省）
-- 2) 审计扩域：动作 +REGISTER / SETTINGS_UPDATE；资源类型 +USER / SETTING（V5 命名规范，重建 CHECK）
create table system_settings (
    id         bigserial primary key,
    key        varchar(64)  not null,
    value      varchar(32)  not null,
    updated_by bigint,
    created_at timestamp(6) not null default now(),
    updated_at timestamp(6) not null default now(),
    constraint uk_system_settings_key unique (key)
);

alter table audit_logs drop constraint if exists ck_audit_logs_action;
alter table audit_logs add constraint ck_audit_logs_action check (action in ('CREATE','UPDATE','START','STOP','RESTART','DELETE','REGISTER','SETTINGS_UPDATE','ADMIN_TRANSFER_WORKSPACE','ADMIN_UPSERT_ANNOUNCEMENT','ADMIN_DELETE_ANNOUNCEMENT','ADMIN_DELETE_WORKSPACE'));

alter table audit_logs drop constraint if exists ck_audit_logs_resource_type;
alter table audit_logs add constraint ck_audit_logs_resource_type check (resource_type in ('SERVER','ENDPOINT','SCENE','WORKSPACE','ANNOUNCEMENT','USER','SETTING'));
