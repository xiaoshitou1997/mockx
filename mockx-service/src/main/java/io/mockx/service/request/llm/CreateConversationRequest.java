package io.mockx.service.request.llm;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;


@Data
@Schema(description = "新建对话的请求体")
public class CreateConversationRequest {
    @NotBlank(message = "{validation.conversation.title.notBlank}")
    @Schema(description = "对话标题，必填", requiredMode = Schema.RequiredMode.REQUIRED)
    private String title;
    @Schema(description = "关联接口主键，服务维度对话可不传")
    private Long endpointId;
}
