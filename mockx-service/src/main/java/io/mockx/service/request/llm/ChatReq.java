package io.mockx.service.request.llm;

import io.mockx.service.entity.enums.AgentModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


@Data
@Schema(description = "发送对话消息的请求体")
public class ChatReq {
    @NotBlank(message = "{validation.chat.content.notBlank}")
    @Size(max = 12000, message = "{validation.chat.content.size}")
    @Schema(description = "用户消息正文，必填，最长 12000 字符", requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 12000)
    private String content;
    @Schema(description = "Agent 运行模式，可选值 PLAN（规划）/BUILD（落地），缺省为 PLAN")
    private AgentModeEnum mode = AgentModeEnum.PLAN;
}
