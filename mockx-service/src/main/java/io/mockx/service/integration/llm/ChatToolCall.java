package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import io.mockx.service.integration.llm.ChatToolCallFunction;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatToolCall {
    private String id;
    private String type;
    private ChatToolCallFunction function;
}
