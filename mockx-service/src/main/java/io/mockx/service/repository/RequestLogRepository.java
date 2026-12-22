package io.mockx.service.repository;

import io.mockx.service.response.dashboard.DashboardLog;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.entity.RequestLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import io.mockx.service.entity.ServerEntity;


public interface RequestLogRepository extends JpaRepository<RequestLogEntity, Long>, JpaSpecificationExecutor<RequestLogEntity> {

    Page<RequestLogEntity> findByServerIdOrderByCreatedAtDesc(Long serverId,
                                                                                              Pageable pageable);

    Page<RequestLogEntity> findByServerIdAndStatusOrderByCreatedAtDesc(
            Long serverId, RequestLogStatusEnum status, Pageable pageable);

    Page<RequestLogEntity> findByServerIdAndEndpointIdOrderByCreatedAtDesc(
            Long serverId, Long endpointId, Pageable pageable);

    @Query("delete from RequestLogEntity l where l.createdAt < :before")
    @Modifying
    int deleteOlderThan(@Param("before") Instant before);

    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :since and l.serverId = :serverId")
    long countSinceByServerId(@Param("serverId") Long serverId, @Param("since") Instant since);

    /** 平台当日请求量（M2 仪表盘）：since=本地时区当日零点。 */
    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :since")
    long countSince(@Param("since") Instant since);
    @Query(value = "select to_char(date_trunc('day', created_at), 'YYYY-MM-DD') as d, status, count(*) from request_logs where created_at >= :since group by 1, 2", nativeQuery = true)
    List<Object[]> countDailyByStatusSince(@Param("since") Instant since);
    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :since and l.status = :status")
    long countSinceAndStatus(@Param("since") Instant since, @Param("status") RequestLogStatusEnum status);

    /** 协议分布（管理台仪表盘 2026-12-22）：窗口内按协议分桶计数；protocol 为 converter 列，native 绕开 JPQL 推断坑。 */
    @Query(value = "select protocol, count(*) from request_logs where created_at >= :since group by protocol", nativeQuery = true)
    List<Object[]> countSinceGroupByProtocol(@Param("since") Instant since);

    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :since and l.serverId = :serverId and l.status = :status")
    long countSinceByServerIdAndStatus(@Param("serverId") Long serverId, @Param("since") Instant since, @Param("status") RequestLogStatusEnum status);

    @Query("select l from RequestLogEntity l where l.serverId = :serverId order by l.id desc")
    List<RequestLogEntity> findRecentByServerId(@Param("serverId") Long serverId, Pageable pageable);

    @Query("select l from RequestLogEntity l where l.serverId = :serverId and l.createdAt >= :since order by l.id desc")
    List<RequestLogEntity> findRecentByServerIdSince(@Param("serverId") Long serverId,
                                                     @Param("since") Instant since,
                                                     Pageable pageable);

    long countByServerId(Long serverId);

    long countByServerIdAndStatus(Long serverId, RequestLogStatusEnum status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.serverId = :serverId")
    Instant findLatestByServerId(@Param("serverId") Long serverId);

    long countByEndpointId(Long endpointId);

    long countByEndpointIdAndStatus(Long endpointId, RequestLogStatusEnum status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.endpointId = :endpointId")
    Instant findLatestByEndpointId(@Param("endpointId") Long endpointId);

    @Query("select count(l) from RequestLogEntity l where l.workspaceId = :workspaceId")
    long countByWorkspaceId(@Param("workspaceId") Long workspaceId);

    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :from and l.createdAt < :to")
    long countByCreatedAtRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(l) from RequestLogEntity l where l.createdAt >= :from and l.createdAt < :to and l.status = :status")
    long countByCreatedAtRangeAndStatus(@Param("from") Instant from, @Param("to") Instant to,
                                        @Param("status") RequestLogStatusEnum status);

    @Query("select count(l) from RequestLogEntity l where l.workspaceId = :workspaceId "
            + "and l.createdAt >= :from and l.createdAt < :to")
    long countByWorkspaceIdAndCreatedAtRange(@Param("workspaceId") Long workspaceId,
                                             @Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(l) from RequestLogEntity l where l.workspaceId = :workspaceId "
            + "and l.createdAt >= :from and l.createdAt < :to and l.status = :status")
    long countByWorkspaceIdAndCreatedAtRangeAndStatus(@Param("workspaceId") Long workspaceId,
                                                      @Param("from") Instant from, @Param("to") Instant to,
                                                      @Param("status") RequestLogStatusEnum status);

    @Query("select count(l) from RequestLogEntity l where l.status = :status and l.workspaceId = :workspaceId")
    long countByWorkspaceIdAndStatus(@Param("workspaceId") Long workspaceId,
                                     @Param("status") RequestLogStatusEnum status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.workspaceId = :workspaceId")
    Instant findLatestByWorkspaceId(@Param("workspaceId") Long workspaceId);

    @Query("select new io.mockx.service.response.dashboard.DashboardLog("
            + "l.id, l.serverId, l.serverName, l.protocol, l.status, l.durationMs, l.createdAt) "
            + "from RequestLogEntity l where l.createdAt >= :since and l.workspaceId = :workspaceId "
            + "order by l.createdAt desc")
    List<DashboardLog> findDashboardByWorkspaceId(@Param("workspaceId") Long workspaceId,
                                                      @Param("since") Instant since,
                                                      Pageable pageable);

    @Query("select count(l) from RequestLogEntity l where l.serverId in "
            + "(select s.id from ServerEntity s where s.userId = :userId)")
    long countByUserId(@Param("userId") Long userId);

    @Query("select count(l) from RequestLogEntity l where l.status = :status and l.serverId in "
            + "(select s.id from ServerEntity s where s.userId = :userId)")
    long countByUserIdAndStatus(@Param("userId") Long userId, @Param("status") RequestLogStatusEnum status);

    @Query("select max(l.createdAt) from RequestLogEntity l where l.serverId in "
            + "(select s.id from ServerEntity s where s.userId = :userId)")
    Instant findLatestByUserId(@Param("userId") Long userId);
}
