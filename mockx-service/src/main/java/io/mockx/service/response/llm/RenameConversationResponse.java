package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.response.llm.ListUserConversationRow;


@Schema(description = "重命名对话响应载体")
@Data
@AllArgsConstructor
public class RenameConversationResponse {
    @Schema(description = "重命名后的对话视图")
    private ListUserConversationRow conversation;
}
