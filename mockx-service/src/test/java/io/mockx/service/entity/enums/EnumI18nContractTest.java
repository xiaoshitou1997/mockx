package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.entity.enums.AgentModeEnum;
import io.mockx.service.entity.enums.AgentRunOperationStatusEnum;
import io.mockx.service.entity.enums.AgentRunStatusEnum;
import io.mockx.service.entity.enums.AttachmentParseStatusEnum;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.entity.enums.AvpTypeEnum;
import io.mockx.service.entity.enums.ConversationStatusEnum;
import io.mockx.service.entity.enums.DiagnosticActionEnum;
import io.mockx.service.entity.enums.DiagnosticSeverityEnum;
import io.mockx.service.entity.enums.MatchResultEnum;
import io.mockx.service.entity.enums.MessageRoleEnum;
import io.mockx.service.entity.enums.PermissionNodeTypeEnum;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.service.entity.enums.RuntimeServerStatusEnum;
import io.mockx.service.entity.enums.ServerDiagnosticCodeEnum;
import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.mockx.service.entity.enums.ServerLimitationEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.entity.enums.TemplateScopeEnum;
import io.mockx.service.entity.enums.TemplateSourceEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.entity.enums.WorkspaceMemberRoleEnum;

class EnumI18nContractTest {

    private static final List<Class<? extends Enum<?>>> DOMAINS = List.of(
            AgentModeEnum.class, AgentRunOperationStatusEnum.class, AgentRunStatusEnum.class, AttachmentParseStatusEnum.class, AvpTypeEnum.class,
            AuditActionEnum.class, AuditResourceTypeEnum.class, ConversationStatusEnum.class, DiagnosticActionEnum.class,
            DiagnosticSeverityEnum.class, MatchResultEnum.class, MessageRoleEnum.class, PermissionNodeTypeEnum.class, ProtocolEnum.class,
            RequestLogStatusEnum.class, ResponseModeEnum.class, RuntimeServerStatusEnum.class, ServerDiagnosticCodeEnum.class,
            ServerEnvironmentEnum.class, ServerLimitationEnum.class, ServerStatusEnum.class, TemplateScopeEnum.class, TemplateSourceEnum.class,
            UserStatusEnum.class, WorkspaceMemberRoleEnum.class);

    @Test
    void everyDomainEnumImplementsLocalizable() {
        List<String> missing = new ArrayList<>();
        for (Class<? extends Enum<?>> domain : DOMAINS) {
            if (!Localizable.class.isAssignableFrom(domain)) {
                missing.add(domain.getSimpleName());
            }
        }
        assertThat(missing).as("enums without Localizable").isEmpty();
    }

    @Test
    void everyConstantLabelResolvesBilingually() {
        ResourceBundle zh = ResourceBundle.getBundle("messages", Locale.SIMPLIFIED_CHINESE);
        ResourceBundle en = ResourceBundle.getBundle("messages", Locale.US);
        List<String> missing = new ArrayList<>();
        for (Class<? extends Enum<?>> domain : DOMAINS) {
            for (Enum<?> constant : domain.getEnumConstants()) {
                String key = ((Localizable) constant).getLocaleKey() + ".label";
                if (!zh.containsKey(key)) {
                    missing.add("zh_CN:" + key);
                }
                if (!en.containsKey(key)) {
                    missing.add("en_US:" + key);
                }
            }
        }
        assertThat(missing).as("missing localized labels").isEmpty();
    }
}
