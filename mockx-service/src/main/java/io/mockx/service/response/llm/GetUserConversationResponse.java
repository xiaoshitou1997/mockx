package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.llm.ListUserConversationRow;

@Schema(description = "查询对话详情响应载体")
@Data
@AllArgsConstructor
public class GetUserConversationResponse {
    @Schema(description = "目标对话视图")
    private ListUserConversationRow conversation;
}
