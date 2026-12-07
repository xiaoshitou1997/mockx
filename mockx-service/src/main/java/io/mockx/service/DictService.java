package io.mockx.service;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.Localizable;
import io.mockx.dto.dict.DictItem;
import io.mockx.enums.AuditActionEnum;
import io.mockx.enums.AuditResourceTypeEnum;
import io.mockx.enums.AvpTypeEnum;
import io.mockx.enums.ConversationStatusEnum;
import io.mockx.enums.ProtocolEnum;
import io.mockx.enums.ResponseModeEnum;
import io.mockx.enums.ServerEnvironmentEnum;
import io.mockx.enums.ServerStatusEnum;
import io.mockx.enums.TemplateScopeEnum;
import io.mockx.enums.UserStatusEnum;
import io.mockx.enums.WorkspaceMemberRoleEnum;
import io.mockx.exception.DictErrorCodeEnum;
import io.mockx.protocol.log.RequestLogStatusEnum;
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
        DOMAINS.put("audit_action", AuditActionEnum.class);
        DOMAINS.put("audit_resource_type", AuditResourceTypeEnum.class);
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

    public List<String> domains() {
        return List.copyOf(DOMAINS.keySet());
    }

    public List<DictItem> values(String domain) {
        Class<? extends Enum<?>> type = Asserts.notNull(DOMAINS.get(domain), DictErrorCodeEnum.DICT_NOT_FOUND);
        Locale locale = LocaleContextHolder.getLocale();
        return Arrays.stream(type.getEnumConstants())
                .map(value -> new DictItem(value.name(), label(value, locale)))
                .toList();
    }

    private String label(Enum<?> value, Locale locale) {
        if (value instanceof Localizable localizable) {
            return messageSource.getMessage(localizable.getLocaleKey() + ".label", null, locale);
        }
        return value.name();
    }
}
