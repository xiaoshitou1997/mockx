package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.server.ListServerRow;

@Schema(description = "克隆 Server 响应载体")
@Data
@AllArgsConstructor
public class CloneServerResponse {
    @Schema(description = "克隆生成的 Server 视图")
    private ListServerRow server;
}
