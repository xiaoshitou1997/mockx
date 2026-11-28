package io.mockx.dto.llm;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;

@Data
public class CreateConversationRequest {
    @NotBlank(message = "{validation.conversation.title.notBlank}")
    private String title;
    private Long endpointId;
}
