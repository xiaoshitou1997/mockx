package io.mockx.service.response.endpoint;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.endpoint.ListEndpointRow;

@Schema(description = "创建 Endpoint 响应载体")
@Data
@AllArgsConstructor
public class CreateEndpointResponse {
    @Schema(description = "创建成功的 Endpoint 视图")
    private ListEndpointRow endpoint;
}
