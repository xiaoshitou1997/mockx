package io.mockx.dto.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatCompletionMessage {
    private String role;
    private String content;
    @JsonProperty("tool_calls")
    private List<ChatToolCall> toolCalls;
}
