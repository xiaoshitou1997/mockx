package io.mockx.service.integration.llm;

import io.mockx.common.error.ServiceException;
import io.mockx.service.config.LlmModel;
import io.mockx.service.config.LlmProperties;
import io.mockx.service.integration.llm.ChatMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.ResourceAccessException;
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

class LlmClientRetryTest {

    private OpenAiChatModel chatModel;
    private LlmProperties properties;
    private MockEnvironment environment;

    @BeforeEach
    void setUp() {
        chatModel = mock(OpenAiChatModel.class);
        properties = new LlmProperties();
        environment = new MockEnvironment();
        environment.setProperty("spring.ai.openai.api-key", "test-key");
        properties.setReadTimeoutMs(1000);
        properties.setRetryMaxAttempts(3);
        properties.setRetryBackoffMs(1);
        LlmModel model = new LlmModel();
        model.setContext(128000);
        properties.setModel(model);
    }

    private LlmClient client() {
        return new LlmClient(chatModel, environment, properties);
    }

    private static ChatMessage userMessage() {
        ChatMessage message = new ChatMessage();
        message.setRole("user");
        message.setContent("hi");
        return message;
    }

    private static RestClientResponseException httpFailure(int status) {
        return new RestClientResponseException("upstream", status, "status", new HttpHeaders(), null, null);
    }

    @Test
    void transientRateLimitIsRetriedUpToTheConfiguredCap() {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(httpFailure(429))
                .thenThrow(httpFailure(429))
                .thenThrow(httpFailure(429));

        ServiceException ex = catchThrowableOfType(
                () -> client().chat(List.of(userMessage())), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(LlmErrorCodeEnum.LLM_UPSTREAM_RATE_LIMITED);
        verify(chatModel, times(3)).call(any(Prompt.class));
    }

    @Test
    void transientFailureFollowedBySuccessReturnsWithoutError() {
        ChatResponse response = mock(ChatResponse.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
        when(response.getResult().getOutput().getText()).thenReturn("ok");
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new ResourceAccessException("connection reset"))
                .thenReturn(response);

        String content = client().chat(List.of(userMessage()));

        assertThat(content).isEqualTo("ok");
        verify(chatModel, times(2)).call(any(Prompt.class));
    }

    @Test
    void authFailureIsNotRetried() {
        when(chatModel.call(any(Prompt.class))).thenThrow(httpFailure(401));

        ServiceException ex = catchThrowableOfType(
                () -> client().chat(List.of(userMessage())), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(LlmErrorCodeEnum.LLM_UPSTREAM_AUTH_FAILED);
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void badRequestIsNotRetried() {
        when(chatModel.call(any(Prompt.class))).thenThrow(httpFailure(400));

        ServiceException ex = catchThrowableOfType(
                () -> client().chat(List.of(userMessage())), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE);
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void singleAttemptConfigurationDisablesRetry() {
        properties.setRetryMaxAttempts(1);
        when(chatModel.call(any(Prompt.class))).thenThrow(httpFailure(503));

        catchThrowableOfType(() -> client().chat(List.of(userMessage())), ServiceException.class);

        verify(chatModel, times(1)).call(any(Prompt.class));
    }
}