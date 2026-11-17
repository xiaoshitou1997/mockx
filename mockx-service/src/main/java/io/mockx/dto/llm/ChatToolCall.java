package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatToolCall {
    private String id;
    private String type;
    private ChatToolCallFunction function;
}
