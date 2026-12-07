package io.mockx.service.repository;

import io.mockx.service.entity.AuditLogEntity;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

    @Query("select a from AuditLogEntity a where "
            + "(:workspaceId is null or a.workspaceId = :workspaceId) "
            + "and (:action is null or a.action = :action) "
            + "and (:resourceType is null or a.resourceType = :resourceType) "
            + "and (:keyword is null or lower(a.resourceName) like lower(concat('%', :keyword, '%')) "
            + "or lower(a.actorName) like lower(concat('%', :keyword, '%'))) ")
    Page<AuditLogEntity> findPage(@Param("workspaceId") Long workspaceId,
                                  @Param("action") AuditActionEnum action,
                                  @Param("resourceType") AuditResourceTypeEnum resourceType,
                                  @Param("keyword") String keyword,
                                  Pageable pageable);
}
