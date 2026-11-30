package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;
import io.mockx.protocol.log.RequestLogStatus;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;

class EnumI18nContractTest {

    private static final List<Class<? extends Enum<?>>> DOMAINS = List.of(
            AgentMode.class, AgentRunOperationStatus.class, AgentRunStatus.class, AttachmentParseStatus.class, AvpType.class,
            AuditAction.class, AuditResourceType.class, ConversationStatus.class, DiagnosticAction.class,
            DiagnosticSeverity.class, MatchResult.class, MessageRole.class, PermissionNodeType.class, Protocol.class,
            RequestLogStatus.class, ResponseMode.class, RuntimeServerStatus.class, ServerDiagnosticCode.class,
            ServerEnvironment.class, ServerLimitation.class, ServerStatus.class, TemplateScope.class, TemplateSource.class,
            UserStatus.class, WorkspaceMemberRole.class);

    @Test
    void everyDomainEnumImplementsI18nEnum() {
        List<String> missing = new ArrayList<>();
        for (Class<? extends Enum<?>> domain : DOMAINS) {
            if (!I18nEnum.class.isAssignableFrom(domain)) {
                missing.add(domain.getSimpleName());
            }
        }
        assertThat(missing).as("enums without I18nEnum").isEmpty();
    }

    @Test
    void everyConstantLabelResolvesBilingually() {
        ResourceBundle zh = ResourceBundle.getBundle("messages", Locale.SIMPLIFIED_CHINESE);
        ResourceBundle en = ResourceBundle.getBundle("messages", Locale.US);
        List<String> missing = new ArrayList<>();
        for (Class<? extends Enum<?>> domain : DOMAINS) {
            for (Enum<?> constant : domain.getEnumConstants()) {
                String key = ((I18nEnum) constant).messageKey();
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
