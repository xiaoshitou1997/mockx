package io.mockx.service.request.server;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "查询 Server 运行管理总览请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GetServerManagementRequest {
    @Schema(description = "近期请求日志条数，默认 20，范围 0-100，0 表示仅取最少一条")
    @Min(value = 0, message = "{validation.server.management.logLimit.min}")
    @Max(value = 100, message = "{validation.server.management.logLimit.max}")
    private int logLimit = 20;
}
