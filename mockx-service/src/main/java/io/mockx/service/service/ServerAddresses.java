package io.mockx.service.service;

/**
 * Mock 服务对外地址解析。
 *
 * <p>配置 {@code MOCKX_MOCK_BASE_URL}（如 {@code https://mockx.cn} 或内网 {@code http://10.7.30.48}）后，
 * 绑定地址为 0.0.0.0/127.0.0.1/:: 等不可路由值的服务器，其「展示主机」以该 URL 的主机为准——
 * 连接示例、列表 DTO、MCP 工具返回同源生效；未配置时保持原语义（0.0.0.0 → 127.0.0.1）。
 * 仅作用于展示面 DTO；实体绑定地址与详情编辑回显（GetServerResp）不受影响。</p>
 */
public final class ServerAddresses {

    private ServerAddresses() {
    }

    public static String displayHost(String rawHost, String baseUrl) {
        String base = hostOf(baseUrl);
        if (base != null && !base.isBlank()) {
            return base;
        }
        if (rawHost == null || rawHost.isBlank() || "0.0.0.0".equals(rawHost) || "::".equals(rawHost)) {
            return "127.0.0.1";
        }
        return rawHost;
    }

    /**
     * 取 base URL 的主机部分：剥离 scheme/userinfo/路径；单冒号数字段按端口剥掉，
     * 多冒号视为裸 IPv6 原样返回，[IPv6] 取方括号内。空/无法解析返回 null。
     */
    static String hostOf(String baseUrl) {
        if (baseUrl == null) {
            return null;
        }
        String s = baseUrl.trim();
        if (s.isEmpty()) {
            return null;
        }
        int scheme = s.indexOf("://");
        if (scheme >= 0) {
            s = s.substring(scheme + 3);
        }
        int slash = s.indexOf('/');
        if (slash >= 0) {
            s = s.substring(0, slash);
        }
        int at = s.lastIndexOf('@');
        if (at >= 0) {
            s = s.substring(at + 1);
        }
        if (s.startsWith("[")) {
            int end = s.indexOf(']');
            return end > 1 ? s.substring(1, end) : null;
        }
        int colon = s.lastIndexOf(':');
        if (colon > 0 && s.indexOf(':') == colon && s.substring(colon + 1).matches("\\d{1,5}")) {
            s = s.substring(0, colon);
        }
        return s.isEmpty() ? null : s;
    }
}
