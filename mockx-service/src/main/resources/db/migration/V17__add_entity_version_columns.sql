-- V17：状态机实体补乐观锁版本列（servers / conversations）
-- 背景：java-guide「数据库与事务」要求存在并发写同一行的状态机实体加 version 乐观锁列（JPA @Version 承载），
-- 与 agent_runs 既有 version 列对齐；存量行回填 0，新行由应用写入递增。
-- 幂等：if not exists 保证重复执行安全。
-- 编号说明：语义来自 standards-alignment 线的 V5 迁移；主迁移链已扩展至 V16，故重编号为 V17。

alter table if exists servers add column if not exists version bigint default 0 not null;
alter table if exists conversations add column if not exists version bigint default 0 not null;
