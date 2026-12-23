package io.mockx.service.web;

import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.repository.AuditLogRepository;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;

/**
 * 审计切面（2026-12-23 方案 E）：环绕标注 {@link Audited} 的写端点，成功返回才落审计行
 * （异常自然抛出=4xx/5xx 不审）。资源 id/name 从响应载体与入参中类型化提取；
 * 审计失败只告警，绝不阻塞业务写操作。
 */
@Aspect
@Component
public class AuditAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditAspect.class);

    private final AuditLogRepository auditLogRepository;
    private final JsonMapper jsonMapper;

    public AuditAspect(AuditLogRepository auditLogRepository, JsonMapper jsonMapper) {
        this.auditLogRepository = auditLogRepository;
        this.jsonMapper = jsonMapper;
    }

    @Around("@annotation(audited)")
    public Object around(ProceedingJoinPoint pjp, Audited audited) throws Throwable {
        Object result = pjp.proceed();
        try {
            write(pjp, audited.value(), result);
        } catch (Exception e) {
            log.warn("audit write failed for {}: {}", pjp.getSignature().toShortString(), e.getMessage());
        }
        return result;
    }

    private void write(ProceedingJoinPoint pjp, AuditEventEnum event, Object result) {
        UserPrincipal actor;
        try {
            actor = SecurityUtils.current();
        } catch (Exception e) {
            return; // 无主请求不审（全部可审端点均需登录）
        }
        AuditLogEntity audit = new AuditLogEntity();
        audit.setWorkspaceId(resolveWorkspace());
        audit.setActorId(actor.getUserId());
        audit.setActorName(actor.getUsername());
        audit.setEvent(event);
        JsonNode body = toJson(result);
        audit.setResourceId(extractId(body, pjp));
        audit.setResourceName(extractName(body, pjp));
        auditLogRepository.save(audit);
    }

    private Long resolveWorkspace() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String head = attrs.getRequest().getHeader("X-Workspace-Id");
            if (head != null && !head.isBlank()) {
                try {
                    return Long.parseLong(head.trim());
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null; // 管理域写操作无工作区上下文（V27 起可空）
    }

    /** 路径尾段数字（更新/删除类）；创建类从响应载体提取（data.id 或 data.<载体>.id）。 */
    private Long extractId(JsonNode body, ProceedingJoinPoint pjp) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String uri = attrs.getRequest().getRequestURI();
            int slash = uri.lastIndexOf('/');
            String last = slash >= 0 ? uri.substring(slash + 1) : "";
            if (!last.isEmpty() && last.chars().allMatch(Character::isDigit)) {
                return Long.parseLong(last);
            }
        }
        Long fromBody = body == null ? null : findValue(body, "id");
        return fromBody != null ? fromBody : 0L;
    }

    /** 资源名：优先响应回显；响应只回 id 时从入参取（name/username/keyName）；兜底 URI。 */
    private String extractName(JsonNode body, ProceedingJoinPoint pjp) {
        java.util.List<JsonNode> sources = new java.util.ArrayList<>();
        if (body != null) {
            sources.add(body);
        }
        for (Object arg : pjp.getArgs()) {
            JsonNode n = toJson(arg);
            if (n != null) {
                sources.add(n);
            }
        }
        for (JsonNode node : sources) {
            for (String field : new String[]{"name", "username", "keyName"}) {
                String name = findText(node, field);
                if (name != null && !name.isBlank()) {
                    return name.length() > 128 ? name.substring(0, 128) : name;
                }
            }
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest().getRequestURI();
        }
        return "";
    }

    private JsonNode toJson(Object value) {
        if (value == null || value instanceof JsonNode) {
            return (JsonNode) value;
        }
        try {
            if (value instanceof org.springframework.http.ResponseEntity<?> re) {
                return jsonMapper.valueToTree(re.getBody());
            }
            return jsonMapper.valueToTree(value);
        } catch (Exception e) {
            return null;
        }
    }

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
