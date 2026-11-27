package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

/**
 * 存活探测端点，供容器编排与监控探活使用。
 * 不访问数据库、Redis 或 OSS；无需认证，因此只返回最小信息。
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    @GetMapping
    public ApiResponse<Map<String, String>> health() {
        return ApiResponse.ok(Collections.singletonMap("status", "UP"));
    }
}
