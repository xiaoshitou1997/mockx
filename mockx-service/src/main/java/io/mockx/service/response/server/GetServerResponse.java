package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.server.ListServerRow;

@Schema(description = "查询 Server 详情响应载体")
@Data
@AllArgsConstructor
public class GetServerResponse {
    @Schema(description = "目标 Server 视图")
    private ListServerRow server;
}
