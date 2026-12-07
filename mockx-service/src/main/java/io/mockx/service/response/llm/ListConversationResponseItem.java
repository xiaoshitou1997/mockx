package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.enums.ConversationStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;


@Data
@AllArgsConstructor
@Schema(description = "服务/接口维度下的对话行")
public class ListConversationResponseItem {
    @Schema(description = "对话主键")
    private Long id;
    @Schema(description = "所属服务主键，接口维度对话可为空")
    private Long serverId;
    @Schema(description = "所属接口主键，服务维度对话为空")
    private Long endpointId;
    @Schema(description = "对话标题")
    private String title;
    @Schema(description = "对话状态，可选值 ACTIVE/ARCHIVED")
    private ConversationStatusEnum status;
}
