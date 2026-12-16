package io.mockx.service.controller;

import tools.jackson.databind.exc.InvalidFormatException;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.web.GlobalExceptionHandler;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.service.entity.enums.ProtocolEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.AgentErrorCodeEnum;
import io.mockx.service.exception.ApiKeyErrorCodeEnum;
import io.mockx.service.exception.AttachmentErrorCodeEnum;
import io.mockx.service.exception.ConversationErrorCodeEnum;
import io.mockx.service.exception.DictErrorCodeEnum;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.LlmErrorCodeEnum;
import io.mockx.service.exception.MessageErrorCodeEnum;
import io.mockx.service.exception.MockPlanErrorCodeEnum;
import io.mockx.service.exception.OssErrorCodeEnum;
import io.mockx.service.exception.PromptErrorCodeEnum;
import io.mockx.service.exception.RequestLogErrorCodeEnum;
import io.mockx.service.exception.RoleErrorCodeEnum;
import io.mockx.service.exception.SceneErrorCodeEnum;
import io.mockx.service.exception.ScriptErrorCodeEnum;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.TemplateErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;

class GlobalExceptionHandlerTest {

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void pinLocale() {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void resetLocale() {
        org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void protocolBindingFailureMapsToProtocolNotSupported() {
        InvalidFormatException cause = new InvalidFormatException(null, "MQTT", "MQTT", ProtocolEnum.class);
        GlobalExceptionHandler handler = handlerWith(List.of(
                ex -> ex.getCause() instanceof InvalidFormatException
                        && ((InvalidFormatException) ex.getCause()).getTargetType() == ProtocolEnum.class
                        ? ServerErrorCodeEnum.PROTOCOL_NOT_SUPPORTED : null));

        io.mockx.common.web.Result<Void> body = handler.handleUnreadableMessage(
                response, new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(body.code()).isEqualTo(ServerErrorCodeEnum.PROTOCOL_NOT_SUPPORTED.getCode());
    }

    @Test
    void otherBindingFailuresFallBackToParamInvalid() {
        InvalidFormatException cause = new InvalidFormatException(null, "x", "x", Integer.class);
        GlobalExceptionHandler handler = handlerWith(List.of());

        io.mockx.common.web.Result<Void> body = handler.handleUnreadableMessage(
                response, new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(body.code()).isEqualTo(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode());
    }

    @Test
    void serviceExceptionRendersLocaleMessageFromKey() {
        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED.getMessage(),
                java.util.Locale.SIMPLIFIED_CHINESE, "缺少 Workspace 上下文");
        GlobalExceptionHandler handler = handlerWith(messageSource, List.of());

        io.mockx.common.web.Result<Void> body = handler.handleServiceException(
                response, new io.mockx.common.error.ServiceException(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED));
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(body.code()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED.getCode());
        assertThat(body.message()).isEqualTo("缺少 Workspace 上下文");
    }

    private GlobalExceptionHandler handlerWith(List<UnreadableBodyCodeResolver> resolvers) {
        StaticMessageSource messageSource = new StaticMessageSource();
        List<ErrorCode[]> families = List.of(
                CommonErrorCodeEnum.values(), AdminErrorCodeEnum.values(), AgentErrorCodeEnum.values(),
                ApiKeyErrorCodeEnum.values(), AttachmentErrorCodeEnum.values(), ConversationErrorCodeEnum.values(),
                DictErrorCodeEnum.values(), EndpointErrorCodeEnum.values(), LlmErrorCodeEnum.values(),
                MessageErrorCodeEnum.values(), MockPlanErrorCodeEnum.values(), OssErrorCodeEnum.values(),
                PromptErrorCodeEnum.values(), RequestLogErrorCodeEnum.values(), RoleErrorCodeEnum.values(),
                SceneErrorCodeEnum.values(), ScriptErrorCodeEnum.values(), ServerErrorCodeEnum.values(),
                TemplateErrorCodeEnum.values(), UserErrorCodeEnum.values(), WorkspaceErrorCodeEnum.values());
        for (ErrorCode[] family : families) {
            for (ErrorCode code : family) {
                messageSource.addMessage(code.getMessage(), java.util.Locale.SIMPLIFIED_CHINESE, "message:" + code.getCode());
            }
        }
        return handlerWith(messageSource, resolvers);
    }

    private GlobalExceptionHandler handlerWith(StaticMessageSource messageSource,
                                               List<UnreadableBodyCodeResolver> resolvers) {
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<UnreadableBodyCodeResolver> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.iterator()).thenReturn(resolvers.iterator());
        return new GlobalExceptionHandler(messageSource, provider);
    }
}
