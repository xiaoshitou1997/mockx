package io.mockx.service.request.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Positive;


/**
 * 管理端配额设置载体：null 表示保持不变；0 及以上为限额，负值非法。
 */
@Schema(description = "管理员设置用户配额请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AdminSetQuotaReq {

    @Schema(description = "服务器数量配额（null=保持不变）")
    @Positive(message = "配额必须为正数")
    private Long quotaServer;

    @Schema(description = "端点数量配额（null=保持不变）")
    @Positive(message = "配额必须为正数")
    private Long quotaEndpoint;

    @Schema(description = "每秒请求配额（null=保持不变）")
    @Positive(message = "配额必须为正数")
    private Long quotaRps;
}
