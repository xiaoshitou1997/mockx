package io.mockx.service.service;

import io.mockx.service.repository.ApiKeyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * API Key 最近使用记录（APIKEYS-DESIGN.md 裁决项 C）：
 * 鉴权是高频路径，同步写库=每请求 +1 UPDATE 不可接受——内存 60s 节流 + 异步落库。
 * 引用方在平台外（脚本/CI/MCP），被引用删除保护无法覆盖；last_used_at 是吊销前影响面判断的唯一依据。
 */
@Service
public class ApiKeyUsageService {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyUsageService.class);

    /** 节流窗口：同一 key 60s 内只落库一次（仪表盘/轮询类高频调用不刷时间） */
    private static final long THROTTLE_MS = 60_000L;

    private final ApiKeyRepository apiKeyRepository;

    /** keyId → 上次落库尝试时刻；条目在 key 被物理删除（update 0 行）时清除 */
    private final ConcurrentHashMap<Long, Long> lastWritten = new ConcurrentHashMap<>();

    public ApiKeyUsageService(ApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    /** 鉴权命中入口（过滤器调用，走代理异步执行）；节流判断在异步线程内完成 */
    @Async
    @Transactional
    public void touch(Long keyId) {
        long now = System.currentTimeMillis();
        Long last = lastWritten.put(keyId, now);
        if (last != null && now - last < THROTTLE_MS) {
            return;
        }
        try {
            if (apiKeyRepository.touchLastUsed(keyId, Instant.now()) == 0) {
                lastWritten.remove(keyId);
            }
        } catch (Exception e) {
            log.debug("api key last-used touch failed: {}", keyId, e);
        }
    }
}
