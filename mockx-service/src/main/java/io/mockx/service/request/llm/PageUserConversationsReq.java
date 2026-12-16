package io.mockx.service.request.llm;

import io.mockx.common.web.PageReq;
import io.mockx.service.entity.enums.ConversationStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "用户对话分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageUserConversationsReq extends PageReq {

        @Schema(description = "按对话标题模糊匹配的关键词，可为空")
        private String keyword;

        @Schema(description = "按对话状态过滤，可选值 ACTIVE/ARCHIVED，为空表示全部状态")
        private ConversationStatusEnum status;

}
