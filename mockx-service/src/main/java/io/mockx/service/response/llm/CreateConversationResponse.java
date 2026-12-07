package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.llm.ListConversationRow;

@Schema(description = "新建对话响应载体")
@Data
@AllArgsConstructor
public class CreateConversationResponse {
    @Schema(description = "新建的对话视图")
    private ListConversationRow conversation;
}
