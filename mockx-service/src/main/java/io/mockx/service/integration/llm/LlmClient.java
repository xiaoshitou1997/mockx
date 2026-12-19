package io.mockx.service.integration.llm;
import io.mockx.common.error.Asserts;

import io.mockx.service.config.LlmProperties;
import io.mockx.service.integration.llm.ChatCompletionChoice;
import io.mockx.service.integration.llm.ChatCompletionMessage;
import io.mockx.service.integration.llm.ChatCompletionResponse;
import io.mockx.service.integration.llm.ChatContentPart;
import io.mockx.service.integration.llm.ChatMessage;
import io.mockx.service.integration.llm.ChatToolCall;
import io.mockx.service.integration.llm.ChatToolCallFunction;
import io.mockx.service.service.AgentTurnResult;
import io.mockx.service.service.ConversationTurn;
import io.mockx.service.service.ToolSpec;
import io.mockx.service.service.TurnPart;
import io.mockx.service.service.TurnToolCall;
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
import org.springframework.util.CollectionUtils;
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

    public LlmClient(OpenAiChatModel chatModel, Environment environment) {
        this.environment = environment;
        this.chatModel = chatModel;
    }

    public String chat(List<ConversationTurn> history) {
        ChatCompletionResponse response = callApi(history, null);
        String content = extractContent(response);
        Asserts.isTrue(content != null, LlmErrorCodeEnum.LLM_NO_CHAT_CONTENT);
        return content;
    }

    public AgentTurnResult chatWithTools(List<ConversationTurn> history, List<ToolSpec> tools) {
        ChatCompletionResponse response = callApi(history, tools);
        Asserts.isTrue(response != null && !CollectionUtils.isEmpty(response.getChoices()),
                LlmErrorCodeEnum.LLM_INVALID_RESPONSE);
        ChatCompletionMessage message = response.getChoices().get(0).getMessage();
        Asserts.isTrue(message != null, LlmErrorCodeEnum.LLM_INVALID_RESPONSE);
        String content = message.getContent() == null ? "" : message.getContent();
        return new AgentTurnResult(content, toBusinessToolCalls(message.getToolCalls()));
    }


    private ChatCompletionResponse callApi(List<ConversationTurn> history, List<ToolSpec> tools) {
        Asserts.isTrue(StringUtils.isNotBlank(environment.getProperty("spring.ai.openai.api-key")),
                LlmErrorCodeEnum.LLM_API_KEY_MISSING);
        try {
            return toProductResponse(chatModel.call(toPrompt(history, tools)));
        } catch (RuntimeException e) {
            throw mapUpstreamFailure(e);
        }
    }

    private ServiceException mapUpstreamFailure(RuntimeException error) {
        RestClientResponseException http = findCause(error, RestClientResponseException.class);
        if (http != null) {
            int status = http.getStatusCode().value();
            LlmErrorCodeEnum code = httpErrorCode(status);
            log.error("LLM upstream request failed: status={}, code={}", status, code.getCode());
            return Asserts.fail(code);
        }
        ResourceAccessException transport = findCause(error, ResourceAccessException.class);
        if (transport != null) {
            LlmErrorCodeEnum code = isTimeout(transport) ? LlmErrorCodeEnum.LLM_UPSTREAM_TIMEOUT
                    : LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE;
            log.error("LLM upstream transport failure: code={}, cause={}", code.getCode(), rootCauseName(transport));
            return Asserts.fail(code);
        }
        log.error("LLM upstream call failed unexpectedly: cause={}", rootCauseName(error));
        return Asserts.fail(LlmErrorCodeEnum.LLM_UPSTREAM_UNAVAILABLE);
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

    private Prompt toPrompt(List<ConversationTurn> history, List<ToolSpec> tools) {
        Map<String, String> toolNamesById = toolNamesById(history);
        List<Message> messages = new ArrayList<>();
        for (ConversationTurn item : history) {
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
                default -> throw Asserts.fail(LlmErrorCodeEnum.LLM_NO_CHAT_CONTENT);
            }
        }
        // Spring AI 2.1：Prompt 携带 options 时整体替换模型默认 options 且不回填（OpenAiChatModel.buildRequestPrompt），
        // 空 builder 还会在构造期落缺省模型 gpt-5-mini（OpenAiChatOptions.DEFAULT_CHAT_MODEL）。必须以 chatModel
        // 默认 options（含 yml/env 的 chat.model）为底座 mutate 拷贝、仅叠加本次调用的工具回调，配置的模型才能生效
        OpenAiChatOptions.Builder options = chatModel.getOptions().mutate();
        if (tools != null && !tools.isEmpty()) {
            options.toolCallbacks(toSchemaOnlyCallbacks(tools));
        }
        return new Prompt(messages, options.build());
    }

    private UserMessage toUserMessage(ConversationTurn item) {
        if (!(item.getContent() instanceof List<?> parts)) {
            return new UserMessage(textOf(item.getContent()));
        }
        StringBuilder text = new StringBuilder();
        List<Media> media = new ArrayList<>();
        for (Object part : parts) {
            if (part instanceof TurnPart typed) {
                collectPart(typed.type(), typed.text(), typed.dataUrl(), text, media);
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
        Asserts.isTrue(header.contains(";base64") && !payload.isEmpty(),
                LlmErrorCodeEnum.LLM_IMAGE_PAYLOAD_INVALID);
        String mimeType = header.substring(5, header.indexOf(';'));
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            log.warn("LLM vision payload is not valid base64");
            throw Asserts.fail(LlmErrorCodeEnum.LLM_IMAGE_PAYLOAD_INVALID);
        }
        return new Media(MimeType.valueOf(mimeType), new ByteArrayResource(bytes));
    }

    private List<AssistantMessage.ToolCall> toAssistantToolCalls(List<TurnToolCall> toolCalls) {
        List<AssistantMessage.ToolCall> result = new ArrayList<>();
        if (toolCalls == null) {
            return result;
        }
        for (TurnToolCall toolCall : toolCalls) {
            result.add(new AssistantMessage.ToolCall(toolCall.id(), "function",
                    toolCall.name(), toolCall.arguments()));
        }
        return result;
    }

    private List<ToolCallback> toSchemaOnlyCallbacks(List<ToolSpec> tools) {
        List<ToolCallback> callbacks = new ArrayList<>();
        for (ToolSpec definition : tools) {
            if (definition == null) {
                continue;
            }
            String name = definition.getName();
            String description = definition.getDescription();
            String schema = JsonUtils.write(definition.getParameters());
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
        boolean emptyResponse = response == null || response.getResult() == null;
        if (emptyResponse) {
            log.error("LLM upstream returned an empty response structure");
        }
        Asserts.isTrue(!emptyResponse, LlmErrorCodeEnum.LLM_INVALID_RESPONSE);
        AssistantMessage output = response.getResult().getOutput();
        boolean missingOutput = output == null;
        if (missingOutput) {
            log.error("LLM upstream returned a response without an output message");
        }
        Asserts.isTrue(!missingOutput, LlmErrorCodeEnum.LLM_INVALID_RESPONSE);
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

    private List<TurnToolCall> toBusinessToolCalls(List<ChatToolCall> toolCalls) {
        if (toolCalls == null) {
            return List.of();
        }
        List<TurnToolCall> result = new ArrayList<>();
        for (ChatToolCall toolCall : toolCalls) {
            ChatToolCallFunction function = toolCall.getFunction();
            if (function == null) {
                continue;
            }
            result.add(new TurnToolCall(toolCall.getId(), function.getName(), function.getArguments()));
        }
        return result;
    }

    private Map<String, String> toolNamesById(List<ConversationTurn> history) {
        Map<String, String> names = new HashMap<>();
        if (history == null) {
            return names;
        }
        for (ConversationTurn item : history) {
            if (!"assistant".equals(safeRole(item)) || item.getToolCalls() == null) {
                continue;
            }
            for (TurnToolCall toolCall : item.getToolCalls()) {
                if (toolCall.id() != null) {
                    names.put(toolCall.id(), toolCall.name());
                }
            }
        }
        return names;
    }

    private String safeRole(ConversationTurn item) {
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
                if (part instanceof TurnPart typed && typed.text() != null) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(typed.text());
                }
            }
            return text.toString();
        }
        return String.valueOf(content);
    }
}
