package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


@Data
@Component
@ConfigurationProperties(prefix = "mockx.app")
public class AppProperties {

    /** 开放自助注册的初始缺省（运行时以 system_settings.registration.enabled 行为准，无行回落本值；env MOCKX_APP_REGISTRATION_ENABLED 可覆盖）。 */
    private boolean registrationEnabled = true;

    /** MCP 工具形态初始缺省：fine_grained=通用 agent 自设计直调 CRUD；delegate=一句话委托 generate_mock（运行时以 system_settings.mcp.tool_surface 行为准；env MOCKX_APP_MCP_TOOL_SURFACE 可覆盖）。 */
    private String mcpToolSurface = "fine_grained";

    /** 会话 Cookie Secure 标志（2026-12-21 推广裁决）：缺省 false 支持 HTTP 直连部署；HTTPS/TLS 部署必须显式置 true
     * （Chromium 对非安全上下文拒收 Secure Cookie，误配会使 HTTP 访问登录态失效；env MOCKX_APP_SESSION_COOKIE_SECURE 可覆盖）。 */
    private boolean sessionCookieSecure = false;
}
