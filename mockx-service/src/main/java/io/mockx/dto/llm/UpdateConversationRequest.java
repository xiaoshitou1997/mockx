package io.mockx.dto.llm;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;

@Data
public class UpdateConversationRequest {
    @NotBlank
    private String title;
}
