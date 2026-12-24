package io.mockx.service.service;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.GetDictResp;
import io.mockx.common.i18n.Option;
import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.entity.enums.AuditResource;
import io.mockx.service.entity.enums.AuditCategory;
import io.mockx.service.entity.enums.AvpTypeEnum;
import io.mockx.service.entity.enums.ConversationStatusEnum;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.entity.enums.TemplateScopeEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.entity.enums.WorkspaceMemberRoleEnum;
import io.mockx.service.exception.DictErrorCodeEnum;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class DictService {

    private static final Map<String, Class<? extends Enum<?>>> DOMAINS = new LinkedHashMap<>();

    static {
        DOMAINS.put("protocol", ProtocolEnum.class);
        DOMAINS.put("avp_type", AvpTypeEnum.class);
        DOMAINS.put("server_status", ServerStatusEnum.class);
        DOMAINS.put("server_environment", ServerEnvironmentEnum.class);
        DOMAINS.put("audit_event", AuditEventEnum.class);
        DOMAINS.put("audit_resource", AuditResource.class);
        DOMAINS.put("request_log_status", RequestLogStatusEnum.class);
        DOMAINS.put("conversation_status", ConversationStatusEnum.class);
        DOMAINS.put("template_scope", TemplateScopeEnum.class);
        DOMAINS.put("user_status", UserStatusEnum.class);
        DOMAINS.put("response_mode", ResponseModeEnum.class);
        DOMAINS.put("workspace_member_role", WorkspaceMemberRoleEnum.class);
    }

    private final MessageSource messageSource;

    public DictService(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /** audit_resource 域 scope=user：只下发用户面可见资源族（category=BUSINESS 事件覆盖的族，
     *  元数据自动推导——纯治理资源族（系统设置/公告）不在用户面下拉出现。 */
    public GetDictResp render(String domain, String scope) {
        Class<? extends Enum<?>> type = Asserts.notNull(DOMAINS.get(domain), DictErrorCodeEnum.DICT_NOT_FOUND);
        Locale locale = LocaleContextHolder.getLocale();
        List<Option> options = Arrays.stream(type.getEnumConstants())
                .filter(value -> visibleToFace(domain, value, scope))
                .map(value -> new Option(value.name(), label(value, locale)))
                .toList();
        return new GetDictResp(options);
    }

    /** 用户面可见性判定：非 audit_resource 域或非 user scope 全放行；audit_resource+user
     *  只放行 category=BUSINESS 事件覆盖的资源族。 */
    private boolean visibleToFace(String domain, Enum<?> value, String scope) {
        if (!"audit_resource".equals(domain) || !"user".equals(scope)) {
            return true;
        }
        if (!(value instanceof AuditResource resource)) {
            return true;
        }
        return java.util.Arrays.stream(AuditEventEnum.values())
                .anyMatch(e -> e.getCategory() == AuditCategory.BUSINESS && e.getResource() == resource);
    }

    private String label(Enum<?> value, Locale locale) {
        if (value instanceof Localizable localizable) {
            return messageSource.getMessage(localizable.getLocaleKey() + ".label", null, locale);
        }
        return value.name();
    }
}
