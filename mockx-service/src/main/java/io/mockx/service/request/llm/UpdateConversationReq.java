package io.mockx.service.request.llm;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


@Data
@Schema(description = "修改对话的请求体")
public class UpdateConversationReq {
    @NotBlank(message = "{validation.conversation.title.notBlank}")
    @Size(max = 128, message = "{validation.conversation.title.size}")
    @Schema(description = "新的对话标题，必填，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    private String title;
}
