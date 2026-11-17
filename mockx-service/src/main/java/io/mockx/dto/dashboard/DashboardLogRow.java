package io.mockx.dto.dashboard;

import io.mockx.enums.Protocol;
import io.mockx.protocol.log.RequestLogStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 仪表盘聚合所需的请求日志轻量投影。
 * 不读取 request/response payload（大文本 LOB），避免在日志量增长后
 * 为趋势、占比等聚合把整行载荷加载进内存。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DashboardLogRow {

    private Long id;
    private Long serverId;
    private String serverName;
    private Protocol protocol;
    private RequestLogStatus status;
    private Long durationMs;
    private LocalDateTime createdAt;
}
