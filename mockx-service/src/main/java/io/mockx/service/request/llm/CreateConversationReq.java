package io.mockx.service.request.llm;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


@Data
@Schema(description = "新建对话的请求体")
public class CreateConversationReq {
    @NotBlank(message = "{validation.conversation.title.notBlank}")
    @Size(max = 128, message = "{validation.conversation.title.size}")
    @Schema(description = "对话标题，必填，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    private String title;
    @Schema(description = "关联接口主键，服务维度对话可不传")
    private Long endpointId;
}
