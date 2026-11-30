package io.mockx.dto.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "恢复对话响应载体")
@Data
@AllArgsConstructor
public class RestoreConversationResponse {
    @Schema(description = "恢复后的对话视图")
    private ListUserConversationRow conversation;
}
