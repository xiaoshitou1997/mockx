package io.mockx.service.request.server;

import io.mockx.common.web.PageReq;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "Server 列表分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageServersReq extends PageReq {

        @Schema(description = "按协议筛选，取值为 ProtocolEnum 枚举名")
        private ProtocolEnum protocol;

        @Schema(description = "按运行状态筛选：STOPPED/STARTING/RUNNING/ERROR")
        private ServerStatusEnum status;

        @Schema(description = "按环境筛选：DEVELOPMENT/TEST/STAGING/PRODUCTION")
        private ServerEnvironmentEnum environment;

        @Schema(description = "按单个标签精确筛选")
        private String tag;

        @Schema(description = "关键字，模糊匹配名称、说明与主机地址")
        private String keyword;

}
