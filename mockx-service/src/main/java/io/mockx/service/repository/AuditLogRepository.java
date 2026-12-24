package io.mockx.service.repository;

import io.mockx.service.entity.AuditLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

    /** 审计保留期清理（UI-DESIGN V1.0 裁决 4）：按 created_at 硬删过期行。 */
    @Modifying
    @Query(value = "DELETE FROM \"audit_logs\" WHERE created_at < CAST(:cutoff AS timestamptz)", nativeQuery = true)
    int deleteExpiredBefore(@Param("cutoff") java.time.OffsetDateTime cutoff);

    /** 用户面=我的操作（actor 界定）+BUSINESS 事件集（category 元数据是可见性边界，治理事件不下发）；
        eventKeyword 模糊：资源前缀命中全族（如 SERVER），或精确事件名（如 SERVER_CREATE）。 */
    @Query(value = "SELECT a.* FROM \"audit_logs\" a WHERE a.actor_id = CAST(:actorId AS bigint) "
            + "AND a.event IN (:visibleEvents) "
            + "AND (CAST(:eventKeyword AS text) IS NULL OR UPPER(a.event) LIKE UPPER(CONCAT('%', CAST(:eventKeyword AS text), '%'))) "
            + "AND (CAST(:keyword AS text) IS NULL OR LOWER(a.actor_name) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%'))) "
            + "AND (CAST(:fromTime AS timestamptz) IS NULL OR a.created_at >= CAST(:fromTime AS timestamptz)) "
            + "AND (CAST(:toTime AS timestamptz) IS NULL OR a.created_at < CAST(:toTime AS timestamptz))",
            nativeQuery = true)
    Page<AuditLogEntity> findPage(@Param("actorId") Long actorId,
                                  @Param("visibleEvents") java.util.Collection<String> visibleEvents,
                                  @Param("eventKeyword") String eventKeyword,
                                  @Param("keyword") String keyword,
                                  @Param("fromTime") java.time.OffsetDateTime fromTime,
                                  @Param("toTime") java.time.OffsetDateTime toTime,
                                  Pageable pageable);

    /** 管理面审计：全平台，无工作区维度（2026-12-23 裁决）。 */
    @Query(value = "SELECT a.* FROM \"audit_logs\" a WHERE "
            + "(CAST(:actorUsername AS text) IS NULL OR LOWER(a.actor_name) LIKE LOWER(CONCAT('%', CAST(:actorUsername AS text), '%'))) "
            + "AND (CAST(:eventKeyword AS text) IS NULL OR UPPER(a.event) LIKE UPPER(CONCAT('%', CAST(:eventKeyword AS text), '%'))) "
            + "AND (CAST(:fromTime AS timestamptz) IS NULL OR a.created_at >= CAST(:fromTime AS timestamptz)) "
            + "AND (CAST(:toTime AS timestamptz) IS NULL OR a.created_at < CAST(:toTime AS timestamptz))",
            nativeQuery = true)
    Page<AuditLogEntity> findAdminPage(@Param("actorUsername") String actorUsername,
                                       @Param("eventKeyword") String eventKeyword,
                                       @Param("fromTime") java.time.OffsetDateTime fromTime,
                                       @Param("toTime") java.time.OffsetDateTime toTime,
                                       Pageable pageable);
}
