-- V36: request_logs 恢复 workspace_id 快照列（V35 裁决修订）
-- 理由：请求日志在服务器删除后仍存活（保留期内），归属语义是「产生时所在工作区」，
-- server 内连接表达不了已删服务器的归属——V35 改 join 后孤儿日志从工作区列表/统计消失（e2e I8 回归）。
-- 快照列不加 FK：工作区删除后日志孤儿保留，归属只作检索维度。
ALTER TABLE request_logs ADD COLUMN IF NOT EXISTS workspace_id BIGINT;

UPDATE request_logs rl SET workspace_id = s.workspace_id
FROM servers s
WHERE rl.server_id = s.id AND rl.workspace_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_request_logs_workspace_created ON request_logs (workspace_id, created_at DESC);
