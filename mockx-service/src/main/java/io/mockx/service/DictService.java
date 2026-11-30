package io.mockx.service;

import io.mockx.common.error.Asserts;
import io.mockx.common.i18n.I18nEnum;
import io.mockx.dto.dict.DictItem;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AvpType;
import io.mockx.enums.AuditResourceType;
import io.mockx.enums.ConversationStatus;
import io.mockx.enums.Protocol;
import io.mockx.enums.ResponseMode;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerStatus;
import io.mockx.enums.TemplateScope;
import io.mockx.enums.UserStatus;
import io.mockx.enums.WorkspaceMemberRole;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.protocol.log.RequestLogStatus;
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
        DOMAINS.put("protocol", Protocol.class);
        DOMAINS.put("avp_type", AvpType.class);
        DOMAINS.put("server_status", ServerStatus.class);
        DOMAINS.put("server_environment", ServerEnvironment.class);
        DOMAINS.put("audit_action", AuditAction.class);
        DOMAINS.put("audit_resource_type", AuditResourceType.class);
        DOMAINS.put("request_log_status", RequestLogStatus.class);
        DOMAINS.put("conversation_status", ConversationStatus.class);
        DOMAINS.put("template_scope", TemplateScope.class);
        DOMAINS.put("user_status", UserStatus.class);
        DOMAINS.put("response_mode", ResponseMode.class);
        DOMAINS.put("workspace_member_role", WorkspaceMemberRole.class);
    }

    private final MessageSource messageSource;

    public DictService(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public List<String> domains() {
        return List.copyOf(DOMAINS.keySet());
    }

    public List<DictItem> values(String domain) {
        Class<? extends Enum<?>> type = Asserts.notNull(DOMAINS.get(domain), MockxErrorCodeEnum.DICT_NOT_FOUND);
        Locale locale = LocaleContextHolder.getLocale();
        return Arrays.stream(type.getEnumConstants())
                .map(value -> new DictItem(value.name(), label(value, locale)))
                .toList();
    }

    private String label(Enum<?> value, Locale locale) {
        if (value instanceof I18nEnum i18nEnum) {
            return messageSource.getMessage(i18nEnum.messageKey(), null, locale);
        }
        return value.name();
    }
}
