package io.mockx.service.response.server;

import io.mockx.service.response.cache.CacheSnapshotItem;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

import io.mockx.service.response.server.ServerSummaryResponse;

@Schema(description = "Server 运行管理总览：基础信息、缓存、业务存储、面板声明、最近请求与会话快照")
@Data
@AllArgsConstructor
public class GetServerManagementResponse {
    @Schema(description = "Server 摘要信息")
    private ServerSummaryResponse server;
    @Schema(description = "该 Server 的缓存条目快照")
    private List<CacheSnapshotItem> cache;
    @Schema(description = "业务存储数据，键为集合名，值为该集合的文档列表")
    private Map<String, List<Map<String, Object>>> store;
    @Schema(description = "管理面板声明列表，未配置时按运行时会话生成默认面板")
    private List<Map<String, Object>> panels;
    @Schema(description = "最近请求日志列表，条数受 logLimit 限制")
    private List<?> recentRequests;
    @Schema(description = "运行时长连接会话快照，服务未启动时为空列表")
    private List<Map<String, Object>> sessions;
}
