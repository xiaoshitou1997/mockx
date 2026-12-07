package io.mockx.enums;

import io.mockx.common.error.Localizable;
import io.mockx.protocol.log.RequestLogStatusEnum;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;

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
        assertThat(missing).as("missing enum labels").isEmpty();
    }
}
