package io.mockx.service.request.llm;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;


@Data
@Schema(description = "修改对话的请求体")
public class UpdateConversationRequest {
    @NotBlank(message = "{validation.conversation.title.notBlank}")
    @Schema(description = "新的对话标题，必填", requiredMode = Schema.RequiredMode.REQUIRED)
    private String title;
}
