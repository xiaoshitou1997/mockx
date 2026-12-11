package io.mockx.service.request.scene;

import java.util.Map;

/**
 * 场景试匹配请求：样例负载与运行态 requestPayload 同形状
 * （HTTP：method/path/headers/query_params/body），由前端按协议预填。
 */
public record SceneDryRunReq(Map<String, Object> payload) {

    public Map<String, Object> safePayload() {
        return payload == null ? Map.of() : payload;
    }
}
