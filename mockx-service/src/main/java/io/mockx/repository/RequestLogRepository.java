package io.mockx.repository;

import io.mockx.dto.dashboard.DashboardLogRow;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.entity.RequestLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface RequestLogRepository extends JpaRepository<RequestLogEntity, Long>, JpaSpecificationExecutor<RequestLogEntity> {

    List<RequestLogEntity> findByServerId(Long serverId);

    Page<RequestLogEntity> findByServerIdOrderByCreatedAtDesc(Long serverId,
                                                                                              Pageable pageable);

    Page<RequestLogEntity> findByServerIdAndStatusOrderByCreatedAtDesc(
            Long serverId, RequestLogStatus status, Pageable pageable);

    Page<RequestLogEntity> findByServerIdAndEndpointIdOrderByCreatedAtDesc(
            Long serverId, Long endpointId, Pageable pageable);

    @Query("select max(l.createdAt) from RequestLogEntity l")
    LocalDateTime findLatest();

    @Query("delete from RequestLogEntity l where l.createdAt < :before")
    @Modifying
    int deleteOlderThan(@Param("before") LocalDateTime before);

    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :since and l.serverId = :serverId")
    long countSinceByServerId(@Param("serverId") Long serverId, @Param("since") LocalDateTime since);

    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :since and l.serverId = :serverId and l.status = :status")
    long countSinceByServerIdAndStatus(@Param("serverId") Long serverId, @Param("since") LocalDateTime since, @Param("status") RequestLogStatus status);

    @Query("select l from RequestLogEntity l where l.serverId = :serverId and l.createdAt >= :since")
    List<RequestLogEntity> findByServerIdSince(@Param("serverId") Long serverId, @Param("since") LocalDateTime since);

    /**
     * 条件匹配校验的有界取数：按 id 倒序只取最近 {@code limit} 条，
     * 避免无 sinceMinutes 时把全量日志（含 LOB 载荷）拉进内存（规范条款 21）。
     */
    @Query("select l from RequestLogEntity l where l.serverId = :serverId order by l.id desc")
    List<RequestLogEntity> findRecentByServerId(@Param("serverId") Long serverId, Pageable pageable);

    @Query("select l from RequestLogEntity l where l.serverId = :serverId and l.createdAt >= :since order by l.id desc")
    List<RequestLogEntity> findRecentByServerIdSince(@Param("serverId") Long serverId,
                                                     @Param("since") LocalDateTime since,
                                                     Pageable pageable);

    long countByStatus(RequestLogStatus status);

    long countByServerId(Long serverId);

    long countByServerIdAndStatus(Long serverId, RequestLogStatus status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.serverId = :serverId")
    LocalDateTime findLatestByServerId(@Param("serverId") Long serverId);

    long countByEndpointId(Long endpointId);

    long countByEndpointIdAndStatus(Long endpointId, RequestLogStatus status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.endpointId = :endpointId")
    LocalDateTime findLatestByEndpointId(@Param("endpointId") Long endpointId);

    @Query("select count(l) from RequestLogEntity l where l.workspaceId = :workspaceId")
    long countByWorkspaceId(@Param("workspaceId") Long workspaceId);

    @Query("select count(l) from RequestLogEntity l where l.status = :status and l.workspaceId = :workspaceId")
    long countByWorkspaceIdAndStatus(@Param("workspaceId") Long workspaceId,
                                     @Param("status") RequestLogStatus status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.workspaceId = :workspaceId")
    LocalDateTime findLatestByWorkspaceId(@Param("workspaceId") Long workspaceId);

    // 仪表盘聚合只取统计所需列：日志量大时避免把 request/response payload（LOB）整行加载；
    // 叠加 Pageable 上限（DashboardService.MAX_AGGREGATE_ROWS）防止时间窗内行数无界
    @Query("select new io.mockx.dto.dashboard.DashboardLogRow("
            + "l.id, l.serverId, l.serverName, l.protocol, l.status, l.durationMs, l.createdAt) "
            + "from RequestLogEntity l where l.createdAt >= :since order by l.createdAt desc")
    List<DashboardLogRow> findDashboardSince(@Param("since") LocalDateTime since, Pageable pageable);

    @Query("select new io.mockx.dto.dashboard.DashboardLogRow("
            + "l.id, l.serverId, l.serverName, l.protocol, l.status, l.durationMs, l.createdAt) "
            + "from RequestLogEntity l where l.createdAt >= :since and l.workspaceId = :workspaceId "
            + "order by l.createdAt desc")
    List<DashboardLogRow> findDashboardByWorkspaceId(@Param("workspaceId") Long workspaceId,
                                                      @Param("since") LocalDateTime since,
                                                      Pageable pageable);

    @Query("select count(l) from RequestLogEntity l where l.serverId in "
            + "(select s.id from ServerEntity s where s.userId = :userId)")
    long countByUserId(@Param("userId") Long userId);

    @Query("select count(l) from RequestLogEntity l where l.status = :status and l.serverId in "
            + "(select s.id from ServerEntity s where s.userId = :userId)")
    long countByUserIdAndStatus(@Param("userId") Long userId, @Param("status") RequestLogStatus status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.serverId in "
            + "(select s.id from ServerEntity s where s.userId = :userId)")
    LocalDateTime findLatestByUserId(@Param("userId") Long userId);
}
