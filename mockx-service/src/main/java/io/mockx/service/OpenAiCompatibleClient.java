package io.mockx.service;

import io.mockx.dto.llm.ChatCompletionMessage;
import io.mockx.dto.llm.ChatCompletionRequest;
import io.mockx.dto.llm.ChatCompletionResponse;
import io.mockx.dto.llm.ChatMessage;
import io.mockx.dto.llm.OpenAiToolDefinition;
import io.mockx.config.LlmProperties;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.util.JsonUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Service
public class OpenAiCompatibleClient {
    private final RestTemplate restTemplate;
    private final LlmProperties properties;

    public OpenAiCompatibleClient(RestTemplate restTemplate, LlmProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public String chat(List<ChatMessage> messages) {
        ChatCompletionResponse response = callApi(messages, null);
        String content = extractContent(response);
        if (content == null) {
            throw BizException.of(ErrorCode.LLM_NO_CHAT_CONTENT);
        }
        return content;
    }

    public ChatCompletionResponse chatWithTools(List<ChatMessage> messages, List<OpenAiToolDefinition> tools) {
        return callApi(messages, tools);
    }

    public boolean supportsVision() {
        return properties.supportsVision();
    }

    private ChatCompletionResponse callApi(List<ChatMessage> messages, List<OpenAiToolDefinition> tools) {
        String apiKey = properties.getApiKey();
        if (StringUtils.isBlank(apiKey)) {
            throw BizException.of(ErrorCode.LLM_API_KEY_MISSING);
        }
        ChatCompletionRequest request = new ChatCompletionRequest(
                properties.getModel().getId(), messages, null,
                (tools == null || tools.isEmpty()) ? null : "auto");
        if (tools != null && !tools.isEmpty()) {
            request.setTools(tools);
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        String response;
        try {
            response = restTemplate.postForObject(properties.getBaseUrl() + "/chat/completions",
                    new HttpEntity<>(JsonUtils.write(request), headers), String.class);
        } catch (org.springframework.web.client.HttpStatusCodeException e) {
            // 上游限流(429)/网关(5xx)转为明确业务错误，避免未处理异常 500
            throw BizException.of(ErrorCode.LLM_UPSTREAM_ERROR);
        } catch (org.springframework.web.client.ResourceAccessException e) {
            // 上游读超时/断连同样转业务错误（轻量推理模型工具环耗时可超 180s 默认读超时）
            throw BizException.of(ErrorCode.LLM_UPSTREAM_ERROR);
        }
        return JsonUtils.read(response, ChatCompletionResponse.class);
    }

    private String extractContent(ChatCompletionResponse response) {
        if (response == null || response.getChoices() == null || response.getChoices().isEmpty()) {
            return null;
        }
        ChatCompletionMessage message = response.getChoices().get(0).getMessage();
        return message == null ? null : message.getContent();
    }
}
