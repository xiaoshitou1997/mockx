package io.mockx.service.integration.llm;

import io.mockx.service.config.LlmProperties;
import io.mockx.service.integration.llm.ChatCompletionChoice;
import io.mockx.service.integration.llm.ChatCompletionMessage;
import io.mockx.service.integration.llm.ChatCompletionResponse;
import io.mockx.service.integration.llm.ChatContentPart;
import io.mockx.service.integration.llm.ChatMessage;
import io.mockx.service.integration.llm.ChatToolCall;
import io.mockx.service.integration.llm.ChatToolCallFunction;
import io.mockx.service.integration.llm.OpenAiToolDefinition;
import io.mockx.common.error.ServiceException;
import io.mockx.common.util.JsonUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.io.InterruptedIOException;

import org.springframework.util.MimeType;
import io.mockx.service.exception.LlmErrorCodeEnum;


@Service
public class LlmClient {

    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);

    private final OpenAiChatModel chatModel;
    private final Environment environment;
    private final LlmProperties properties;

    public LlmClient(OpenAiChatModel chatModel, Environment environment, LlmProperties properties) {
        this.environment = environment;
        this.chatModel = chatModel;
        this.properties = properties;
    }

    public String chat(List<ChatMessage> history) {
        ChatCompletionResponse response = callApi(history, null);
        String content = extractContent(response);
        if (content == null) {
            throw new ServiceException(LlmErrorCodeEnum.LLM_NO_CHAT_CONTENT);
        }
        return content;
    }

    public ChatCompletionResponse chatWithTools(List<ChatMessage> history, List<OpenAiToolDefinition> tools) {
        return callApi(history, tools);
    }


    private ChatCompletionResponse callApi(List<ChatMessage> history, List<OpenAiToolDefinition> tools) {
        if (StringUtils.isBlank(environment.getProperty("spring.ai.openai.api-key"))) {
            throw new ServiceException(LlmErrorCodeEnum.LLM_API_KEY_MISSING);
        }
        Prompt prompt = toPrompt(history, tools);
        int maxAttempts = Math.max(1, properties.getRetryMaxAttempts());
        ServiceException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return toProductResponse(chatModel.call(prompt));
            } catch (RuntimeException e) {
                ServiceException mapped = mapUpstreamFailure(e);
                if (!isTransientUpstream(e) || attempt == maxAttempts) {
                    throw mapped;
                }
                lastFailure = mapped;
                sleepBeforeRetry(attempt);
            }
        }
        throw lastFailure;
    }

    private boolean isTransientUpstream(RuntimeException error) {
        RestClientResponseException http = findCause(error, RestClientResponseException.class);
        if (http != null) {
            int status = http.getStatusCode().value();
            return status == 429 || status >= 500;
        }
        return findCause(error, ResourceAccessException.class) != null;
    }

    private void sleepBeforeRetry(int attempt) {
        long base = Math.max(0L, properties.getRetryBackoffMs()) * (1L << (attempt - 1));
        long jitter = java.util.concurrent.ThreadLocalRandom.current().nextLong(Math.max(1L, base / 2));
        try {
            Thread.sleep(base + jitter);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE);
        }
    }

    private ServiceException mapUpstreamFailure(RuntimeException error) {
        RestClientResponseException http = findCause(error, RestClientResponseException.class);
        if (http != null) {
            int status = http.getStatusCode().value();
            LlmErrorCodeEnum code = httpErrorCode(status);
            log.error("LLM upstream request failed: status={}, code={}", status, code.getCode());
            return new ServiceException(code);
        }
        ResourceAccessException transport = findCause(error, ResourceAccessException.class);
        if (transport != null) {
            LlmErrorCodeEnum code = isTimeout(transport) ? LlmErrorCodeEnum.LLM_UPSTREAM_TIMEOUT
                    : LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE;
            log.error("LLM upstream transport failure: code={}, cause={}", code.getCode(), rootCauseName(transport));
            return new ServiceException(code);
        }
        log.error("LLM upstream call failed unexpectedly: cause={}", rootCauseName(error));
        return new ServiceException(LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE);
    }

    private LlmErrorCodeEnum httpErrorCode(int status) {
        if (status == 429) {
            return LlmErrorCodeEnum.LLM_UPSTREAM_RATE_LIMITED;
        }
        if (status == 401 || status == 403) {
            return LlmErrorCodeEnum.LLM_UPSTREAM_AUTH_FAILED;
        }
        return LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE;
    }

    private <T extends Throwable> T findCause(Throwable error, Class<T> type) {
        Throwable current = error;
        while (current != null) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return null;
    }

    private boolean isTimeout(Throwable error) {
        return findCause(error, SocketTimeoutException.class) != null
                || findCause(error, HttpTimeoutException.class) != null
                || findCause(error, InterruptedIOException.class) != null;
    }

    private String rootCauseName(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getClass().getSimpleName();
    }

    private String extractContent(ChatCompletionResponse response) {
        if (response == null || response.getChoices() == null || response.getChoices().isEmpty()) {
            return null;
        }
        ChatCompletionMessage message = response.getChoices().get(0).getMessage();
        return message == null ? null : message.getContent();
    }

    private Prompt toPrompt(List<ChatMessage> history, List<OpenAiToolDefinition> tools) {
        Map<String, String> toolNamesById = toolNamesById(history);
        List<Message> messages = new ArrayList<>();
        for (ChatMessage item : history) {
            switch (safeRole(item)) {
                case "system" -> messages.add(new SystemMessage(textOf(item.getContent())));
                case "user" -> messages.add(toUserMessage(item));
                case "assistant" -> messages.add(AssistantMessage.builder()
                        .content(textOf(item.getContent()))
                        .properties(Map.of())
                        .toolCalls(toAssistantToolCalls(item.getToolCalls()))
                        .build());
                case "tool" -> messages.add(ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse(
                                item.getToolCallId(),
                                toolNamesById.getOrDefault(item.getToolCallId(), ""),
                                textOf(item.getContent()))))
                        .build());
                default -> throw new ServiceException(LlmErrorCodeEnum.LLM_NO_CHAT_CONTENT);
            }
        }
        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder();
        if (tools != null && !tools.isEmpty()) {
            options.toolCallbacks(toSchemaOnlyCallbacks(tools));
        }
        return new Prompt(messages, options.build());
    }

    private UserMessage toUserMessage(ChatMessage item) {
        if (!(item.getContent() instanceof List<?> parts)) {
            return new UserMessage(textOf(item.getContent()));
        }
        StringBuilder text = new StringBuilder();
        List<Media> media = new ArrayList<>();
        for (Object part : parts) {
            if (part instanceof ChatContentPart typed) {
                collectPart(typed.getType(), typed.getText(), typed.getImageUrl() == null ? null : typed.getImageUrl().getUrl(), text, media);
            } else if (part instanceof Map<?, ?> raw) {
                Object imageUrl = ((Map<?, ?>) raw.get("image_url")) instanceof Map<?, ?> holder ? holder.get("url") : null;
                collectPart(String.valueOf(raw.get("type")),
                        raw.get("text") == null ? null : String.valueOf(raw.get("text")),
                        imageUrl == null ? null : String.valueOf(imageUrl), text, media);
            }
        }
        UserMessage.Builder builder = UserMessage.builder().text(text.toString());
        if (!media.isEmpty()) {
            builder.media(media);
        }
        return builder.build();
    }

    private void collectPart(String type, String text, String dataUrl, StringBuilder textSink, List<Media> mediaSink) {
        if ("text".equals(type) && text != null) {
            if (textSink.length() > 0) {
                textSink.append('\n');
            }
            textSink.append(text);
        } else if ("image_url".equals(type) && dataUrl != null) {
            mediaSink.add(toMedia(dataUrl));
        }
    }

    private Media toMedia(String dataUrl) {
        int comma = dataUrl.indexOf(',');
        String header = comma > 0 ? dataUrl.substring(0, comma) : "";
        String payload = comma > 0 ? dataUrl.substring(comma + 1) : "";
        if (!header.contains(";base64") || payload.isEmpty()) {
            throw new ServiceException(LlmErrorCodeEnum.LLM_IMAGE_PAYLOAD_INVALID);
        }
        String mimeType = header.substring(5, header.indexOf(';'));
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            log.warn("LLM vision payload is not valid base64");
            throw new ServiceException(LlmErrorCodeEnum.LLM_IMAGE_PAYLOAD_INVALID);
        }
        return new Media(MimeType.valueOf(mimeType), new ByteArrayResource(bytes));
    }

    private List<AssistantMessage.ToolCall> toAssistantToolCalls(List<ChatToolCall> toolCalls) {
        List<AssistantMessage.ToolCall> result = new ArrayList<>();
        if (toolCalls == null) {
            return result;
        }
        for (ChatToolCall toolCall : toolCalls) {
            ChatToolCallFunction function = toolCall.getFunction();
            if (function == null) {
                continue;
            }
            result.add(new AssistantMessage.ToolCall(toolCall.getId(), "function",
                    function.getName(), function.getArguments()));
        }
        return result;
    }

    private List<ToolCallback> toSchemaOnlyCallbacks(List<OpenAiToolDefinition> tools) {
        List<ToolCallback> callbacks = new ArrayList<>();
        for (OpenAiToolDefinition definition : tools) {
            if (definition == null || definition.getFunction() == null) {
                continue;
            }
            String name = definition.getFunction().getName();
            String description = definition.getFunction().getDescription();
            String schema = JsonUtils.write(definition.getFunction().getParameters());
            callbacks.add(new ToolCallback() {
                @Override
                public ToolDefinition getToolDefinition() {
                    return ToolDefinition.builder().name(name).description(description).inputSchema(schema).build();
                }

                @Override
                public String call(String toolInput) {
                    throw new IllegalStateException("tool execution is orchestrated by MockX agent loop");
                }
            });
        }
        return callbacks;
    }

    private ChatCompletionResponse toProductResponse(ChatResponse response) {
        if (response == null || response.getResult() == null) {
            log.error("LLM upstream returned an empty response structure");
            throw new ServiceException(LlmErrorCodeEnum.LLM_INVALID_RESPONSE);
        }
        AssistantMessage output = response.getResult().getOutput();
        if (output == null) {
            log.error("LLM upstream returned a response without an output message");
            throw new ServiceException(LlmErrorCodeEnum.LLM_INVALID_RESPONSE);
        }
        String content = output.getText();
        List<ChatToolCall> toolCalls = toProductToolCalls(output);
        return new ChatCompletionResponse(List.of(new ChatCompletionChoice(
                new ChatCompletionMessage("assistant", content, toolCalls.isEmpty() ? null : toolCalls))));
    }

    private List<ChatToolCall> toProductToolCalls(AssistantMessage output) {
        List<ChatToolCall> toolCalls = new ArrayList<>();
        if (output.getToolCalls() == null) {
            return toolCalls;
        }
        int index = 0;
        for (AssistantMessage.ToolCall toolCall : output.getToolCalls()) {
            String id = StringUtils.isNotBlank(toolCall.id()) ? toolCall.id() : "call_" + (++index);
            toolCalls.add(new ChatToolCall(id, "function",
                    new ChatToolCallFunction(toolCall.name(), toolCall.arguments())));
        }
        return toolCalls;
    }

    private Map<String, String> toolNamesById(List<ChatMessage> history) {
        Map<String, String> names = new HashMap<>();
        if (history == null) {
            return names;
        }
        for (ChatMessage item : history) {
            if (!"assistant".equals(safeRole(item)) || item.getToolCalls() == null) {
                continue;
            }
            for (ChatToolCall toolCall : item.getToolCalls()) {
                if (toolCall.getFunction() != null && toolCall.getId() != null) {
                    names.put(toolCall.getId(), toolCall.getFunction().getName());
                }
            }
        }
        return names;
    }

    private String safeRole(ChatMessage item) {
        return item == null || item.getRole() == null ? "" : item.getRole();
    }

    private String textOf(Object content) {
        if (content == null) {
            return "";
        }
        if (content instanceof String s) {
            return s;
        }
        if (content instanceof List<?> parts) {
            StringBuilder text = new StringBuilder();
            for (Object part : parts) {
                if (part instanceof ChatContentPart typed && typed.getText() != null) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(typed.getText());
                } else if (part instanceof Map<?, ?> raw && raw.get("text") != null) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(raw.get("text"));
                }
            }
            return text.toString();
        }
        return String.valueOf(content);
    }
}
