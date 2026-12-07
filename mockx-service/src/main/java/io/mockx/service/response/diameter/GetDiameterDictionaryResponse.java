package io.mockx.service.response.diameter;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.response.diameter.AvpDefinitionResponse;


@Schema(description = "查询 Diameter AVP 字典响应载体")
@Data
@AllArgsConstructor
public class GetDiameterDictionaryResponse {
    @Schema(description = "全部 AVP 定义列表")
    private List<AvpDefinitionResponse> definitions;
}
