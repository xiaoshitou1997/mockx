package io.mockx.service.response.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/** 工作区成员列表响应载体（非分页全量列表容器：items 字段，行元素复用不因分页另造） */
@Schema(description = "工作区成员列表响应载体")
@Data
@AllArgsConstructor
public class ListWorkspaceMemberResponse {
    @Schema(description = "行元素列表")
    private List<ListWorkspaceMemberResponseItem> items;
}
