package io.mockx.dto.llm;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;

@Data
public class CreateConversationRequest {
    @NotBlank
    private String title;
    private Long endpointId;
}
