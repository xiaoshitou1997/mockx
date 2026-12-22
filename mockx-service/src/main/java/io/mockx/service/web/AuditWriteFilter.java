package io.mockx.service.web;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.Map;

/**
 * 写操作审计拦截（2026-12-22 审计改造）：用户面 /api/** 与治理面 /admin-api/** 的全部
 * POST/PUT/DELETE/PATCH 成功写操作统一落审计，资源覆盖由架构保证而非手工埋点纪律
 * （历史 7 处手工埋点同批退役：只承载 resourceName 语义且新增资源必漏，clone/api-key/
 * 工作区协作/模板/附件/用户管理全漏过）。
 *
 * <p>排除：认证会话噪声（login/logout，register 走 recordRegister 显式通道）、MCP 面
 * （/mcp JSON-RPC，挂账）、调试与系统面（request-logs/scripts/diameter/dicts/dashboard）。
 * 失败写（4xx/5xx）不审，只审成功落库的写操作。
 *
 * <p>必须注册在 Spring Security 链之后（WebAuditConfig 显式设定 order），否则
 * SecurityContext 未恢复、actor 取不到。
 */
public class AuditWriteFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuditWriteFilter.class);

    /** 末段动词 → 动作（优先于 HTTP method 语义）：start/stop/restart 等路径型动作。 */
    private static final Map<String, AuditActionEnum> VERB_ACTIONS = Map.ofEntries(
            Map.entry("start", AuditActionEnum.START),
            Map.entry("stop", AuditActionEnum.STOP),
            Map.entry("restart", AuditActionEnum.RESTART),
            Map.entry("revoke", AuditActionEnum.DELETE),
            Map.entry("invite", AuditActionEnum.CREATE),
            Map.entry("transfer", AuditActionEnum.UPDATE),
            Map.entry("enable", AuditActionEnum.UPDATE),
            Map.entry("disable", AuditActionEnum.UPDATE),
            Map.entry("clone", AuditActionEnum.CREATE),
            Map.entry("import", AuditActionEnum.CREATE));

    private final AuditLogRepository auditLogRepository;
    private final JsonMapper jsonMapper;

    public AuditWriteFilter(AuditLogRepository auditLogRepository, JsonMapper jsonMapper) {
        this.auditLogRepository = auditLogRepository;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (!(uri.startsWith("/api/") || uri.startsWith("/admin-api/"))) {
            return true;
        }
        // 认证会话噪声与显式通道（register 有 recordRegister）
        if (uri.startsWith("/api/auth/")) {
            return true;
        }
        // 调试与系统面（只读为主，record 落地为系统行为）
        if (uri.startsWith("/api/request-logs") || uri.startsWith("/api/scripts")
                || uri.startsWith("/api/diameter") || uri.startsWith("/api/dicts")
                || uri.startsWith("/api/health")) {
            return true;
        }
        HttpMethod method = HttpMethod.valueOf(request.getMethod());
        return method != HttpMethod.POST && method != HttpMethod.PUT
                && method != HttpMethod.DELETE && method != HttpMethod.PATCH;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        ContentCachingRequestWrapper req = new ContentCachingRequestWrapper(request, 1024 * 1024);
        ContentCachingResponseWrapper wrap = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(req, wrap);
            if (wrap.getStatus() < 400) {
                try {
                    audit(req, wrap);
                } catch (Exception e) {
                    // 审计失败绝不阻塞业务写操作
                    log.warn("audit write failed for {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
                }
            }
        } finally {
            wrap.copyBodyToResponse();
        }
    }

    private void audit(ContentCachingRequestWrapper request, ContentCachingResponseWrapper wrap) throws IOException {
        UserPrincipal actor = null;
        try {
            actor = SecurityUtils.current();
        } catch (Exception e) {
            return; // 无主请求不审（全部可审路径均需登录）
        }
        AuditActionEnum action = resolveAction(request);
        AuditResourceTypeEnum resourceType = resolveResource(request.getRequestURI());
        if (action == null || resourceType == null) {
            return; // 未映射路径：宁缺勿错，后续按资源入册补充映射
        }
        JsonNode body = null;
        byte[] content = wrap.getContentAsByteArray();
        if (content.length > 0) {
            try {
                body = jsonMapper.readTree(content);
            } catch (Exception e) {
                body = null; // 非法 JSON 响应不阻塞审计主流程
            }
        }
        JsonNode reqBody = null;
        byte[] reqContent = request.getContentAsByteArray();
        if (reqContent.length > 0) {
            try {
                reqBody = jsonMapper.readTree(reqContent);
            } catch (Exception e) {
                reqBody = null; // 非 JSON 请求体（multipart 等）忽略
            }
        }
        AuditLogEntity audit = new AuditLogEntity();
        audit.setWorkspaceId(resolveWorkspace(request));
        audit.setActorId(actor.getUserId());
        audit.setActorName(actor.getUsername());
        audit.setAction(action);
        audit.setResourceType(resourceType);
        audit.setResourceId(extractId(request, body));
        audit.setResourceName(extractName(body, reqBody, request));
        auditLogRepository.save(audit);
    }

    private AuditActionEnum resolveAction(HttpServletRequest request) {
        String uri = request.getRequestURI();
        int slash = uri.lastIndexOf('/');
        String last = slash >= 0 ? uri.substring(slash + 1) : uri;
        AuditActionEnum verb = VERB_ACTIONS.get(last);
        if (verb != null) {
            return verb;
        }
        return switch (request.getMethod()) {
            case "POST" -> AuditActionEnum.CREATE;
            case "PUT", "PATCH" -> AuditActionEnum.UPDATE;
            case "DELETE" -> AuditActionEnum.DELETE;
            default -> null;
        };
    }

    private AuditResourceTypeEnum resolveResource(String uri) {
        String[] seg = uri.split("/");
        // /api/servers/{id}/endpoints → 次级子资源承载独立类型；其余按首资源段
        if (seg.length > 4 && "servers".equals(seg[2])) {
            switch (seg[4]) {
                case "endpoints": return AuditResourceTypeEnum.ENDPOINT;
                case "scenes": return AuditResourceTypeEnum.SCENE;
                case "attachments": return AuditResourceTypeEnum.ATTACHMENT;
                default: return AuditResourceTypeEnum.SERVER;
            }
        }
        String first = seg.length > 2 ? seg[2] : "";
        return switch (first) {
            case "servers", "endpoints" -> first.equals("servers") ? AuditResourceTypeEnum.SERVER : AuditResourceTypeEnum.ENDPOINT;
            case "scenes" -> AuditResourceTypeEnum.SCENE;
            case "api-keys" -> AuditResourceTypeEnum.API_KEY;
            case "workspaces" -> AuditResourceTypeEnum.WORKSPACE;
            case "templates" -> AuditResourceTypeEnum.TEMPLATE;
            case "attachments" -> AuditResourceTypeEnum.ATTACHMENT;
            case "conversations" -> AuditResourceTypeEnum.CONVERSATION;
            case "users" -> AuditResourceTypeEnum.USER;
            case "settings" -> AuditResourceTypeEnum.SETTING;
            default -> null;
        };
    }

    private Long resolveWorkspace(HttpServletRequest request) {
        String head = request.getHeader("X-Workspace-Id");
        if (head == null || head.isBlank()) {
            return null; // 管理域写操作无工作区上下文（workspace_id 可空，V27 起）
        }
        try {
            return Long.parseLong(head.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 路径尾段数字（更新/删除类）；创建类从响应载体提取（data.id 或 data.<载体>.id）。 */
    private Long extractId(HttpServletRequest request, JsonNode body) {
        String uri = request.getRequestURI();
        int slash = uri.lastIndexOf('/');
        String last = slash >= 0 ? uri.substring(slash + 1) : "";
        if (!last.isEmpty() && last.chars().allMatch(Character::isDigit)) {
            return Long.parseLong(last);
        }
        Long fromBody = body == null ? null : findValue(body, "id");
        return fromBody != null ? fromBody : 0L;
    }

    /** 资源名：优先响应回显，创建类响应只回 id 时从请求体取（POST 请求体必带业务 name），兜底路径。 */
    private String extractName(JsonNode body, JsonNode reqBody, HttpServletRequest request) {
        for (JsonNode node : new JsonNode[]{body, reqBody}) {
            if (node == null) {
                continue;
            }
            for (String field : new String[]{"name", "username", "keyName"}) {
                String name = findText(node, field);
                if (name != null && !name.isBlank()) {
                    return name.length() > 128 ? name.substring(0, 128) : name;
                }
            }
        }
        return request.getRequestURI();
    }

    /** data 自身或 data.<载体对象> 上的数值字段（响应载体契约：${Action}${Entity}Response/data 包装）。 */
    private Long findValue(JsonNode body, String field) {
        JsonNode data = body.has("data") ? body.get("data") : body;
        if (data == null || !data.isObject()) {
            return null;
        }
        if (data.has(field) && data.get(field).canConvertToLong()) {
            return data.get(field).asLong();
        }
        for (JsonNode child : data) {
            if (child.isObject() && child.has(field) && child.get(field).canConvertToLong()) {
                return child.get(field).asLong();
            }
        }
        return null;
    }

    private String findText(JsonNode body, String field) {
        JsonNode data = body.has("data") ? body.get("data") : body;
        if (data == null || !data.isObject()) {
            return null;
        }
        if (data.has(field) && data.get(field).isTextual()) {
            return data.get(field).asText();
        }
        for (JsonNode child : data) {
            if (child.isObject() && child.has(field) && child.get(field).isTextual()) {
                return child.get(field).asText();
            }
        }
        return null;
    }
}
