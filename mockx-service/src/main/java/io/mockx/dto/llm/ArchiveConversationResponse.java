package io.mockx.dto.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "归档对话响应载体")
@Data
@AllArgsConstructor
public class ArchiveConversationResponse {
    @Schema(description = "归档后的对话视图")
    private ListUserConversationRow conversation;
}
