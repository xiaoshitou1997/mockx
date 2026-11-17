package io.mockx.dto.llm;

import io.mockx.enums.AgentMode;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class ChatRequest {
    @NotBlank
    @Size(max = 12000)
    private String content;
    private AgentMode mode = AgentMode.PLAN;
}
