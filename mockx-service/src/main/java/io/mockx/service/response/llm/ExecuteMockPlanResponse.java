package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 执行 Mock 方案响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "执行 Mock 方案响应载体")
@Data
@AllArgsConstructor
public class ExecuteMockPlanResponse {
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

    public ExecuteMockPlanResponse(ListMessageResponseItem message) {
        this.id = message.getId();
        this.agentRunId = message.getAgentRunId();
        this.role = message.getRole();
        this.content = message.getContent();
        this.attachments = message.getAttachments();
    }
}
