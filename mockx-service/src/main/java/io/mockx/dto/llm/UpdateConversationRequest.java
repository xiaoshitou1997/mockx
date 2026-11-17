package io.mockx.dto.llm;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class UpdateConversationRequest {
    @NotBlank
    private String title;
}
