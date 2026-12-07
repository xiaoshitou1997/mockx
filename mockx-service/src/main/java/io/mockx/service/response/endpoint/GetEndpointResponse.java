package io.mockx.service.response.endpoint;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.endpoint.ListEndpointRow;

@Schema(description = "查询 Endpoint 详情响应载体")
@Data
@AllArgsConstructor
public class GetEndpointResponse {
    @Schema(description = "目标 Endpoint 视图")
    private ListEndpointRow endpoint;
}
