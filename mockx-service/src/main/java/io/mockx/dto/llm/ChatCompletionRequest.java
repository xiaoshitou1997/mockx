package io.mockx.dto.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

import io.mockx.dto.llm.OpenAiToolDefinition;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatCompletionRequest {
    private String model;
    private List<ChatMessage> messages;
    private List<OpenAiToolDefinition> tools;
    @JsonProperty("tool_choice")
    private String toolChoice;
}
