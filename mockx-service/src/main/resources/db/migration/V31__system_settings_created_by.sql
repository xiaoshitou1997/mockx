-- V30 建表遗漏 BaseEntity 审计列 created_by（生产 ddl-auto=validate 拦截：missing column [created_by]），本迁移补齐
alter table system_settings add column if not exists created_by bigint;
