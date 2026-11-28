package io.mockx.dto.llm;

import io.mockx.enums.AgentMode;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Data
public class ChatRequest {
    @NotBlank(message = "{validation.chat.content.notBlank}")
    @Size(max = 12000, message = "{validation.chat.content.size}")
    private String content;
    private AgentMode mode = AgentMode.PLAN;
}
