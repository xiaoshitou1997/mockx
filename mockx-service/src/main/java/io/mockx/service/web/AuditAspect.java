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

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * 审计切面（2026-12-23 方案 E）：环绕标注 {@link Audited} 的写端点，成功返回才落审计行
 * （异常自然抛出=4xx/5xx 不审）。资源 id/name 从响应载体与入参中类型化提取；
 * 审计失败只告警，绝不阻塞业务写操作。
 */
@Aspect
@Component
public class AuditAspect {

        private static final Logger log = LoggerFactory.getLogger(AuditAspect.class);

        /** 载荷封顶（序列化字符数）；超限存截断标记——载荷完整性让位于库容。 */
        private static final int MAX_PAYLOAD_CHARS = 32 * 1024;

        /** 敏感字段名（小写比对）：password/secret/token/key 家族，请求与响应两侧都掩码。 */
        private static final Set<String> SENSITIVE_FIELDS = Set.of(
                "password", "oldpassword", "newpassword", "confirmpassword",
                "secret", "clientsecret", "privatekey", "key", "keypem", "publickey", "token", "accesstoken", "refreshtoken", "apikey", "accesskey");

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
        audit.setActorId(actor.getUserId());
        audit.setActorName(actor.getUsername());
        audit.setEvent(event);
        JsonNode body = toJson(result);
                audit.setRequestPayload(payloadSnapshot(buildRequestPayload(pjp)));
                audit.setResponsePayload(payloadSnapshot(dataOnly(body)));
                auditLogRepository.save(audit);
    }




        /** 请求载荷（V35）：对象形入参顶层字段合并（后者覆盖）；非对象入参收进 _args；结构化对象剔除。 */
        private JsonNode buildRequestPayload(ProceedingJoinPoint pjp) {
            ObjectNode merged = jsonMapper.createObjectNode();
            List<JsonNode> extra = new ArrayList<>();
            for (Object arg : pjp.getArgs()) {
                if (isStructural(arg)) {
                    continue;
                }
                JsonNode node = toJson(arg);
                if (node == null) {
                    continue;
                }
                if (!node.isObject()) {
                    extra.add(node);
                    continue;
                }
                node.properties().forEach(entry -> merged.set(entry.getKey(), entry.getValue()));
            }
            if (!extra.isEmpty()) {
                merged.set("_args", jsonMapper.valueToTree(extra));
            }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            merged.set("uri", jsonMapper.valueToTree(attrs.getRequest().getRequestURI()));
        }
            return merged;
        }

        private boolean isStructural(Object arg) {
            return arg instanceof jakarta.servlet.ServletRequest
                    || arg instanceof jakarta.servlet.ServletResponse
                    || arg instanceof org.springframework.validation.BindingResult
                    || arg instanceof org.springframework.web.multipart.MultipartFile;
        }

        /** 响应只存业务 data（包络 code/message 是传输噪声，不入证）。 */
        private JsonNode dataOnly(JsonNode body) {
            if (body != null && body.isObject() && body.has("data")) {
                return body.get("data");
            }
            return body;
        }

        /** 敏感字段递归掩码（API_KEY_CREATE 响应里的唯一一次明文 key 是硬约束）。 */
        private JsonNode redact(JsonNode node) {
            if (node instanceof ObjectNode obj) {
                List<String> names = new ArrayList<>();
                obj.properties().forEach(entry -> names.add(entry.getKey()));
                for (String name : names) {
                    if (SENSITIVE_FIELDS.contains(name.toLowerCase())) {
                        obj.put(name, "***");
                    } else {
                        redact(obj.get(name));
                    }
                }
            } else if (node instanceof ArrayNode arr) {
                arr.forEach(this::redact);
            }
            return node;
        }

        /** 序列化+封顶；空对象/缺失返回 null（无载荷事件不存空壳）。 */
        private String payloadSnapshot(JsonNode node) {
            if (node == null || node.isMissingNode() || (node.isObject() && node.isEmpty())) {
                return null;
            }
            String json = jsonMapper.writeValueAsString(redact(node));
            return json.length() > MAX_PAYLOAD_CHARS
                    ? "{\"truncated\":true,\"originalSize\":" + json.length() + "}"
                    : json;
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
