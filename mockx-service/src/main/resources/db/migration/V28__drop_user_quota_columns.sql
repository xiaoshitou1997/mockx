-- 配额退役（2026-12-19 用户裁决）：MockX 是能力工具不是计量服务，配额概念不成立——
-- 全链摘除（字段/端点/UI/仪表盘汇总）。真出现多团队资源独占时按业务本质重设。
alter table users drop column if exists quota_server;
alter table users drop column if exists quota_endpoint;
alter table users drop column if exists quota_rps;
