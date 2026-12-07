package io.mockx.service.response.llm;

import io.mockx.service.enums.ConversationStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


/**
 * 新建对话响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "新建对话响应载体")
@Data
@AllArgsConstructor
public class CreateConversationResponse {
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

    public CreateConversationResponse(ListConversationResponseItem conversation) {
        this.id = conversation.getId();
        this.serverId = conversation.getServerId();
        this.endpointId = conversation.getEndpointId();
        this.title = conversation.getTitle();
        this.status = conversation.getStatus();
    }
}
