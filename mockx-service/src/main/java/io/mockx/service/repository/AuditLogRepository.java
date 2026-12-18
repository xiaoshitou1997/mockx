package io.mockx.service.repository;

import io.mockx.service.entity.AuditLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

    @Query(value = "SELECT a.* FROM \"audit_logs\" a WHERE "
            + "(CAST(:workspaceId AS bigint) IS NULL OR a.workspace_id = CAST(:workspaceId AS bigint)) "
            + "AND (CAST(:action AS text) IS NULL OR a.action = CAST(:action AS text)) "
            + "AND (CAST(:resourceType AS text) IS NULL OR a.resource_type = CAST(:resourceType AS text)) "
            + "AND (CAST(:keyword AS text) IS NULL OR LOWER(a.resource_name) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) "
            + "OR LOWER(a.actor_name) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')))",
            nativeQuery = true)
    Page<AuditLogEntity> findPage(@Param("workspaceId") Long workspaceId,
                                  @Param("action") String action,
                                  @Param("resourceType") String resourceType,
                                  @Param("keyword") String keyword,
                                  Pageable pageable);

    /** 管理面跨工作区审计检索（/admin-api/audit-logs/page）：不做归属校验，全平台可见。 */
    @Query(value = "SELECT a.* FROM \"audit_logs\" a WHERE "
            + "(CAST(:workspaceId AS bigint) IS NULL OR a.workspace_id = CAST(:workspaceId AS bigint)) "
            + "AND (CAST(:actorUsername AS text) IS NULL OR LOWER(a.actor_name) LIKE LOWER(CONCAT('%', CAST(:actorUsername AS text), '%'))) "
            + "AND (CAST(:actionKeyword AS text) IS NULL OR LOWER(a.action) LIKE LOWER(CONCAT('%', CAST(:actionKeyword AS text), '%'))) "
            + "AND (CAST(:fromTime AS timestamptz) IS NULL OR a.created_at >= CAST(:fromTime AS timestamptz)) "
            + "AND (CAST(:toTime AS timestamptz) IS NULL OR a.created_at < CAST(:toTime AS timestamptz))",
            nativeQuery = true)
    Page<AuditLogEntity> findAdminPage(@Param("workspaceId") Long workspaceId,
                                       @Param("actorUsername") String actorUsername,
                                       @Param("actionKeyword") String actionKeyword,
                                       @Param("fromTime") java.time.OffsetDateTime fromTime,
                                       @Param("toTime") java.time.OffsetDateTime toTime,
                                       Pageable pageable);
}
