package io.mockx.service;

import io.mockx.config.LlmProperties;
import io.mockx.dto.llm.ChatCompletionChoice;
import io.mockx.dto.llm.ChatCompletionMessage;
import io.mockx.dto.llm.ChatCompletionResponse;
import io.mockx.dto.llm.ChatContentPart;
import io.mockx.dto.llm.ChatMessage;
import io.mockx.dto.llm.ChatToolCall;
import io.mockx.dto.llm.ChatToolCallFunction;
import io.mockx.dto.llm.OpenAiToolDefinition;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.util.JsonUtils;
import org.apache.commons.lang3.StringUtils;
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
import org.springframework.stereotype.Service;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.util.MimeType;
/**
 * Unified exit point for LLM calls (Spring AI OpenAiChatModel, pointing at the LiteLLM gateway or any OpenAI-compatible endpoint).
 * Tool calls use "framework internal execution disabled + our own explicit tool loop": per-tool interception for AgentRun
 * (recording / cancellation / BLOCKED state) is carried by MockxAgentTools; Spring AI's automatic tool execution does not fit (deviation recorded in the delivery notes).
 * Externally, the product ChatCompletion* DTOs remain the currency; the ConversationService tool loop needs no awareness of the transport layer.
 */
@Service
public class LlmChatClient {

    private final OpenAiChatModel chatModel;
    private final LlmProperties properties;

    public LlmChatClient(OpenAiChatModel chatModel, LlmProperties properties) {
        this.chatModel = chatModel;
        this.properties = properties;
    }

    public String chat(List<ChatMessage> history) {
        ChatCompletionResponse response = callApi(history, null);
        String content = extractContent(response);
        if (content == null) {
            throw new ServiceException(MockxErrorCodeEnum.LLM_NO_CHAT_CONTENT);
        }
        return content;
    }

    public ChatCompletionResponse chatWithTools(List<ChatMessage> history, List<OpenAiToolDefinition> tools) {
        return callApi(history, tools);
    }

    public boolean supportsVision() {
        return properties.supportsVision();
    }

    private ChatCompletionResponse callApi(List<ChatMessage> history, List<OpenAiToolDefinition> tools) {
        if (StringUtils.isBlank(properties.getApiKey())) {
            throw new ServiceException(MockxErrorCodeEnum.LLM_API_KEY_MISSING);
        }
        Prompt prompt = toPrompt(history, tools);
        ChatResponse response;
        try {
            response = chatModel.call(prompt);
        } catch (RestClientResponseException | ResourceAccessException e) {
            // Upstream rate limiting (429) / gateway errors (5xx) / read timeouts / disconnects are uniformly converted to business errors, avoiding an unhandled-exception 500
            throw new ServiceException(MockxErrorCodeEnum.LLM_UPSTREAM_ERROR);
        }
        return toProductResponse(response);
    }

    private String extractContent(ChatCompletionResponse response) {
        if (response == null || response.getChoices() == null || response.getChoices().isEmpty()) {
            return null;
        }
        ChatCompletionMessage message = response.getChoices().get(0).getMessage();
        return message == null ? null : message.getContent();
    }

    // ── Request side: product messages → Spring AI messages ──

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
                default -> throw new ServiceException(MockxErrorCodeEnum.LLM_NO_CHAT_CONTENT);
            }
        }
        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder();
        if (tools != null && !tools.isEmpty()) {
            // Declare tool schemas only: 2.1 calls the ChatModel directly without executing tools, returning raw tool_calls for the MockX Agent loop to orchestrate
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

    /** A data URL looks like data:image/png;base64,xxx; non-base64 data URLs are treated as a business failure. */
    private Media toMedia(String dataUrl) {
        int comma = dataUrl.indexOf(',');
        String header = comma > 0 ? dataUrl.substring(0, comma) : "";
        String payload = comma > 0 ? dataUrl.substring(comma + 1) : "";
        if (!header.contains(";base64") || payload.isEmpty()) {
            throw new ServiceException(MockxErrorCodeEnum.LLM_NO_VISION);
        }
        String mimeType = header.substring(5, header.indexOf(';'));
        byte[] bytes = Base64.getDecoder().decode(payload);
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

    // ── Tool schemas: declaration only, no execution (internalToolExecutionEnabled=false) ──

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

    // ── Response side: Spring AI → product ChatCompletionResponse ──

    private ChatCompletionResponse toProductResponse(ChatResponse response) {
        if (response == null || response.getResult() == null) {
            return new ChatCompletionResponse(List.of());
        }
        AssistantMessage output = response.getResult().getOutput();
        String content = output == null ? null : output.getText();
        List<ChatToolCall> toolCalls = new ArrayList<>();
        if (output != null && output.getToolCalls() != null) {
            int index = 0;
            for (AssistantMessage.ToolCall toolCall : output.getToolCalls()) {
                String id = StringUtils.isNotBlank(toolCall.id()) ? toolCall.id() : "call_" + (++index);
                toolCalls.add(new ChatToolCall(id, "function",
                        new ChatToolCallFunction(toolCall.name(), toolCall.arguments())));
            }
        }
        return new ChatCompletionResponse(List.of(new ChatCompletionChoice(
                new ChatCompletionMessage("assistant", content, toolCalls.isEmpty() ? null : toolCalls))));
    }

    private Map<String, String> toolNamesById(List<ChatMessage> history) {
        Map<String, String> names = new HashMap<>();
        if (history != null) {
            for (ChatMessage item : history) {
                if ("assistant".equals(safeRole(item)) && item.getToolCalls() != null) {
                    for (ChatToolCall toolCall : item.getToolCalls()) {
                        if (toolCall.getFunction() != null && toolCall.getId() != null) {
                            names.put(toolCall.getId(), toolCall.getFunction().getName());
                        }
                    }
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
                    if (text.length() > 0) text.append('\n');
                    text.append(typed.getText());
                } else if (part instanceof Map<?, ?> raw && raw.get("text") != null) {
                    if (text.length() > 0) text.append('\n');
                    text.append(raw.get("text"));
                }
            }
            return text.toString();
        }
        return String.valueOf(content);
    }
}
