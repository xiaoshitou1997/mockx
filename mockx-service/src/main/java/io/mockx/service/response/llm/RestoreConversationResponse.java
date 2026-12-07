package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.response.llm.ListUserConversationRow;


@Schema(description = "恢复对话响应载体")
@Data
@AllArgsConstructor
public class RestoreConversationResponse {
    @Schema(description = "恢复后的对话视图")
    private ListUserConversationRow conversation;
}
