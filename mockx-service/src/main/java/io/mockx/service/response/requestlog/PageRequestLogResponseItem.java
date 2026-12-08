package io.mockx.service.response.requestlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;


@Schema(description = "请求日志行，描述一次模拟请求的完整处理记录")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PageRequestLogResponseItem {

    @Schema(description = "请求日志 ID")
    private Long id;

    @Schema(description = "链路追踪 ID，用于关联同一次调用的多条记录")
    private String traceId;

    @Schema(description = "所属服务器 ID")
    private Long serverId;

    @Schema(description = "所属工作区 ID")
    private Long workspaceId;

    @Schema(description = "所属服务器名称")
    private String serverName;

    @Schema(description = "匹配到的端点 ID，未匹配到端点时为空")
    private Long endpointId;

    @Schema(description = "匹配到的端点名称，未匹配到端点时为空")
    private String endpointName;

    @Schema(description = "命中的场景 ID，未命中场景时为空")
    private Long sceneId;

    @Schema(description = "命中的场景名称，未命中场景时为空")
    private String sceneName;

    @Schema(description = "服务器是否处于运行可用状态")
    private boolean serverAvailable;

    @Schema(description = "请求协议名称，取值 HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS", example = "HTTP")
    private String protocol;

    @Schema(description = "请求载荷，协议相关的动态结构，无固定字段")
    private Map<String, Object> requestPayload;

    @Schema(description = "响应载荷，协议相关的动态结构，无固定字段；失败时为空")
    private Map<String, Object> responsePayload;

    @Schema(description = "请求状态，取值 MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR", example = "MATCHED")
    private String status;

    @Schema(description = "失败原因描述，仅状态为 ERROR 等失败场景时有值")
    private String errorMessage;

    @Schema(description = "请求处理耗时（毫秒），未记录时为空")
    private Long durationMs;

    @Schema(description = "请求记录时间")
    private Instant createdAt;
}
