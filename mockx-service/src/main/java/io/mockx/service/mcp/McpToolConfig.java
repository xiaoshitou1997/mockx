package io.mockx.service.mcp;

import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MCP 工具注册：把 MockxMcpTools 的 @Tool 方法经 MethodToolCallbackProvider 暴露给
 * spring-ai-starter-mcp-server-webmvc（Streamable HTTP，/mcp 端点）。
 * 注意：不采用 @McpTool 注解扫描——其桥接的 schema 生成不认 required=false（全参必填，2026-12-19 实证）。
 */
@Configuration
public class McpToolConfig {

    @Bean
    public MethodToolCallbackProvider mockxMcpToolProvider(MockxMcpTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
