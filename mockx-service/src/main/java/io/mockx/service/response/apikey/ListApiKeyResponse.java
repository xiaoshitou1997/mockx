package io.mockx.service.response.apikey;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/** API Key 列表响应载体（非分页全量列表容器：items 字段，行元素复用不因分页另造） */
@Schema(description = "API Key 列表响应载体")
@Data
@AllArgsConstructor
public class ListApiKeyResponse {
    @Schema(description = "行元素列表")
    private List<ListApiKeyResponseItem> items;
}
