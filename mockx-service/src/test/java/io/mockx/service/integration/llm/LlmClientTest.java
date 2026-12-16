package io.mockx.service.integration.llm;

import io.mockx.common.error.ServiceException;
import io.mockx.service.service.ConversationTurn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;
import io.mockx.service.exception.LlmErrorCodeEnum;
import io.mockx.service.integration.llm.LlmClient;

/**
 * LlmClient 门面语义：降级检查、上游异常到业务码的一次性映射。
 * 瞬时故障重试由 OpenAI SDK 客户端内置（spring.ai.openai.chat.max-retries），不在本方测试范围。
 */
class LlmClientTest {

    private OpenAiChatModel chatModel;
    private MockEnvironment environment;

    @BeforeEach
    void setUp() {
        chatModel = mock(OpenAiChatModel.class);
        environment = new MockEnvironment();
        environment.setProperty("spring.ai.openai.api-key", "test-key");
    }

    private LlmClient client() {
        return new LlmClient(chatModel, environment);
    }

    private static ConversationTurn userMessage() {
        ConversationTurn message = new ConversationTurn();
        message.setRole("user");
        message.setContent("hi");
        return message;
    }

    private static RestClientResponseException httpFailure(int status) {
        return new RestClientResponseException("upstream", status, "status", new HttpHeaders(), null, null);
    }

    @Test
    void rateLimitMapsToRateLimitedBusinessCode() {
        when(chatModel.call(any(Prompt.class))).thenThrow(httpFailure(429));

        ServiceException ex = catchThrowableOfType(
                () -> client().chat(List.of(userMessage())), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(LlmErrorCodeEnum.LLM_UPSTREAM_RATE_LIMITED);
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void authFailureMapsToAuthFailedBusinessCode() {
        when(chatModel.call(any(Prompt.class))).thenThrow(httpFailure(401));

        ServiceException ex = catchThrowableOfType(
                () -> client().chat(List.of(userMessage())), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(LlmErrorCodeEnum.LLM_UPSTREAM_AUTH_FAILED);
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void badRequestMapsToUpstreamUnavailable() {
        when(chatModel.call(any(Prompt.class))).thenThrow(httpFailure(400));

        ServiceException ex = catchThrowableOfType(
                () -> client().chat(List.of(userMessage())), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE);
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void missingApiKeyFailsBeforeAnyUpstreamCall() {
        environment.setProperty("spring.ai.openai.api-key", "");

        ServiceException ex = catchThrowableOfType(
                () -> client().chat(List.of(userMessage())), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(LlmErrorCodeEnum.LLM_API_KEY_MISSING);
        verify(chatModel, times(0)).call(any(Prompt.class));
    }
}
