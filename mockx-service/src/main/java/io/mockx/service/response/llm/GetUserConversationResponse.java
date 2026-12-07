package io.mockx.service.response.llm;

import io.mockx.service.enums.ConversationStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;

/**
 * 查询对话详情响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "查询对话详情响应载体")
@Data
@AllArgsConstructor
public class GetUserConversationResponse {
    @Schema(description = "对话主键")
    private Long id;
    @Schema(description = "所属服务主键")
    private Long serverId;
    @Schema(description = "所属服务名称")
    private String serverName;
    @Schema(description = "所属接口主键，服务维度对话为空")
    private Long endpointId;
    @Schema(description = "所属接口名称，服务维度对话为空")
    private String endpointName;
    @Schema(description = "对话标题")
    private String title;
    @Schema(description = "对话状态，可选值 ACTIVE/ARCHIVED")
    private ConversationStatusEnum status;
    @Schema(description = "创建时间")
    private Instant createdAt;
    @Schema(description = "最近更新时间")
    private Instant updatedAt;

    public GetUserConversationResponse(ListUserConversationResponseItem conversation) {
        this.id = conversation.getId();
        this.serverId = conversation.getServerId();
        this.serverName = conversation.getServerName();
        this.endpointId = conversation.getEndpointId();
        this.endpointName = conversation.getEndpointName();
        this.title = conversation.getTitle();
        this.status = conversation.getStatus();
        this.createdAt = conversation.getCreatedAt();
        this.updatedAt = conversation.getUpdatedAt();
    }
}
