package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import io.mockx.service.response.llm.MessageAttachmentResponse;

@Data
@AllArgsConstructor
@Schema(description = "对话中的一条消息")
public class ListMessageResponseItem {
    @Schema(description = "消息主键")
    private Long id;
    @Schema(description = "产生该消息的 Agent 运行主键，纯文本消息为空")
    private Long agentRunId;
    @Schema(description = "消息角色，取值 user（用户）/assistant（模型回复）")
    private String role;
    @Schema(description = "消息正文")
    private String content;
    @Schema(description = "消息关联的附件列表，无附件时为空列表")
    private List<MessageAttachmentResponse> attachments;
}
