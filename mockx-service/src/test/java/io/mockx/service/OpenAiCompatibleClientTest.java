package io.mockx.service;

import io.mockx.dto.llm.ChatMessage;
import io.mockx.config.LlmProperties;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenAiCompatibleClientTest {

    @Mock RestTemplate restTemplate;
    LlmProperties properties = new LlmProperties();

    @BeforeEach
    void setUp() {
        properties.setBaseUrl("http://llm.local");
        properties.setApiKey("sk-test");
        properties.getModel().setId("gpt-x");
    }

    private OpenAiCompatibleClient client() {
        return new OpenAiCompatibleClient(restTemplate, properties);
    }

    private ChatMessage message(String content) {
        return new ChatMessage("user", content, null, null);
    }

    @Test
    void chatReturnsContentFromResponse() {
        when(restTemplate.postForObject(eq("http://llm.local/chat/completions"), any(HttpEntity.class), eq(String.class)))
                .thenReturn("{\"choices\":[{\"message\":{\"content\":\"hello world\"}}]}");
        assertEquals("hello world", client().chat(Collections.singletonList(message("hi"))));
    }

    @Test
    void chatThrowsWhenApiKeyMissing() {
        properties.setApiKey(null);
        BizException e = assertThrows(BizException.class, () -> client().chat(Collections.singletonList(message("hi"))));
        assertEquals(ErrorCode.LLM_API_KEY_MISSING, e.getErrorCode());
    }

    @Test
    void chatThrowsWhenContentMissing() {
        when(restTemplate.postForObject(eq("http://llm.local/chat/completions"), any(HttpEntity.class), eq(String.class)))
                .thenReturn("{\"choices\":[{\"message\":{}}]}");
        BizException e = assertThrows(BizException.class, () -> client().chat(Collections.singletonList(message("hi"))));
        assertEquals(ErrorCode.LLM_NO_CHAT_CONTENT, e.getErrorCode());
    }

    @Test
    void chatThrowsWhenContentNull() {
        when(restTemplate.postForObject(eq("http://llm.local/chat/completions"), any(HttpEntity.class), eq(String.class)))
                .thenReturn("{\"choices\":[{\"message\":{\"content\":null}}]}");
        assertThrows(BizException.class, () -> client().chat(Collections.singletonList(message("hi"))));
    }

    @Test
    void supportsVisionDelegatesToProperties() {
        assertEquals(properties.supportsVision(), client().supportsVision());
    }

    @Test
    void chatWithToolsDeserializesOpenAiToolCalls() {
        when(restTemplate.postForObject(eq("http://llm.local/chat/completions"), any(HttpEntity.class), eq(String.class)))
                .thenReturn("{\"choices\":[{\"message\":{\"tool_calls\":[{\"id\":\"call-1\",\"type\":\"function\",\"function\":{\"name\":\"get_server_info\",\"arguments\":\"{}\"}}]}}]}");

        io.mockx.dto.llm.ChatCompletionResponse response = client().chatWithTools(Collections.singletonList(message("hi")),
                Collections.singletonList(io.mockx.dto.llm.OpenAiToolDefinition.function("get_server_info", "info", new LinkedHashMap<>())));

        assertEquals("get_server_info", response.getChoices().get(0).getMessage().getToolCalls().get(0).getFunction().getName());
    }
}
