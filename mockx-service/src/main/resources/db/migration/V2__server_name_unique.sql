-- V2：servers 工作区内名称唯一（库层约束兜底）
-- 背景：应用层 create/update 以「先查后写」保证名称唯一，并发下可穿透；
-- 库层约束作为最后防线（java-guide「数据库与事务」：业务唯一性用 UNIQUE）。
-- 幂等性：存量环境若已有重复名称，唯一索引会创建失败；此处先改名去重（保留最早一条原名）。
-- 注意：端口不做全局唯一（同一端口可在不同主机/工作区复用，实际占用由运行态判定）。

-- 1) 存量重名去重：同 workspace 下按 id 升序，第二条起追加序号后缀
with ranked as (
    select id,
           name,
           workspace_id,
           row_number() over (partition by workspace_id, name order by id) as rn
    from servers
)
update servers s
set name = s.name || '-' || r.rn
from ranked r
where s.id = r.id
  and r.rn > 1;

-- 2) 建立工作区内名称唯一索引
create unique index if not exists uk_servers_workspace_name
    on servers (workspace_id, name);
