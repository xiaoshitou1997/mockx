package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/** 当前用户会话列表响应载体（非分页全量列表容器：items 字段，行元素复用不因分页另造） */
@Schema(description = "当前用户会话列表响应载体")
@Data
@AllArgsConstructor
public class ListUserConversationResponse {
    @Schema(description = "行元素列表")
    private List<ListUserConversationResponseItem> items;
}
