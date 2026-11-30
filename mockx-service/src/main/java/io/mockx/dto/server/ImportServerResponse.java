package io.mockx.dto.server;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "导入配置创建 Server 响应载体")
@Data
@AllArgsConstructor
public class ImportServerResponse {
    @Schema(description = "导入生成的 Server 视图")
    private ListServerRow server;
}
