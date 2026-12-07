package io.mockx.service.response.dashboard;

import io.mockx.service.enums.ProtocolEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "按协议聚合的请求数量分布项")
@Data
@AllArgsConstructor
public class ProtocolBreakdownResponse {

    @Schema(description = "协议，取值 HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS")
    private ProtocolEnum protocol;

    @Schema(description = "该协议在统计时间窗内的请求数量")
    private long count;
}
