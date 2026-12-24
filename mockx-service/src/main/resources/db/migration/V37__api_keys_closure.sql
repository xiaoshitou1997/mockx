-- V37: API Key 闭环重造（APIKEYS-DESIGN.md 裁决落地）
-- 1) last_used_at：X-API-Key 鉴权命中即「最近使用」，60s 节流异步落库——吊销前影响面判断的唯一依据
--    （引用方在平台外，删除保护无法覆盖，使用痕迹是替代品）
ALTER TABLE api_keys ADD COLUMN IF NOT EXISTS last_used_at TIMESTAMPTZ;

-- 2) 存量同名收敛（2026-12-24 实弹教训：生产库已有 e2e 残留同名 active 行，直接建索引会炸迁移）：
--    同用户 active 域内保留最早一条（id 最小），其余行改名 `原名(截54)~id`——保留可用性（key 明文不变），
--    名字冲突域腾出；54+1+7(id) ≤ 64 列宽。
UPDATE api_keys k
SET name = left(k.name, 54) || '~' || k.id
WHERE k.active AND EXISTS (
    SELECT 1 FROM api_keys older
    WHERE older.active
      AND older.user_id = k.user_id
      AND older.name = k.name
      AND older.id < k.id);

-- 3) 名称唯一域 = 同用户 + active 行（已吊销不占名，物理删除后自然腾出）；
--    业务校验（API_KEY_NAME_DUPLICATE）给友好文案，partial 唯一索引兜底并发竞态
CREATE UNIQUE INDEX IF NOT EXISTS uk_api_keys_user_active_name
    ON api_keys (user_id, name) WHERE active;
