package io.mockx.service.service;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.GetDictResponse;
import io.mockx.common.i18n.Option;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import io.mockx.service.enums.AvpTypeEnum;
import io.mockx.service.enums.ConversationStatusEnum;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.service.enums.ServerEnvironmentEnum;
import io.mockx.service.enums.ServerStatusEnum;
import io.mockx.service.enums.TemplateScopeEnum;
import io.mockx.service.enums.UserStatusEnum;
import io.mockx.service.enums.WorkspaceMemberRoleEnum;
import io.mockx.service.exception.DictErrorCodeEnum;
import io.mockx.service.protocol.log.RequestLogStatusEnum;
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

    public GetDictResponse render(String domain) {
        Class<? extends Enum<?>> type = Asserts.notNull(DOMAINS.get(domain), DictErrorCodeEnum.DICT_NOT_FOUND);
        Locale locale = LocaleContextHolder.getLocale();
        List<Option> options = Arrays.stream(type.getEnumConstants())
                .map(value -> new Option(value.name(), label(value, locale)))
                .toList();
        return new GetDictResponse(options);
    }

    private String label(Enum<?> value, Locale locale) {
        if (value instanceof Localizable localizable) {
            return messageSource.getMessage(localizable.getLocaleKey() + ".label", null, locale);
        }
        return value.name();
    }
}
