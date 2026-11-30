package io.mockx.dto.server;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "更新 Server 响应载体")
@Data
@AllArgsConstructor
public class UpdateServerResponse {
    @Schema(description = "更新后的 Server 视图")
    private ListServerRow server;
}
