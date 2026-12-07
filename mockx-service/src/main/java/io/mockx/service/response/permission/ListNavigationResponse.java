package io.mockx.service.response.permission;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.response.permission.GetNavigationEntryResponse;


@Schema(description = "查询导航入口响应载体")
@Data
@AllArgsConstructor
public class ListNavigationResponse {
    @Schema(description = "当前用户可见的导航入口列表")
    private List<GetNavigationEntryResponse> entries;
}
