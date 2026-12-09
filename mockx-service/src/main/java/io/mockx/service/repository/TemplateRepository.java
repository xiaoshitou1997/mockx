package io.mockx.service.repository;

import io.mockx.service.entity.TemplateEntity;
import io.mockx.service.enums.TemplateScopeEnum;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;


public interface TemplateRepository extends JpaRepository<TemplateEntity, Long> {

    int MAX_TEMPLATE_ROWS = 200;

    List<TemplateEntity> findByScope(TemplateScopeEnum scope);

    List<TemplateEntity> findTop200ByScope(TemplateScopeEnum scope);

    List<TemplateEntity> findByScopeAndWorkspaceId(TemplateScopeEnum scope, Long workspaceId);

    List<TemplateEntity> findTop200ByScopeAndWorkspaceId(TemplateScopeEnum scope, Long workspaceId);

    List<TemplateEntity> findByScopeAndUserId(TemplateScopeEnum scope, Long userId);

    List<TemplateEntity> findTop200ByScopeAndUserId(TemplateScopeEnum scope, Long userId);

    Optional<TemplateEntity> findByNameAndScope(String name, TemplateScopeEnum scope);

    Optional<TemplateEntity> findByNameAndScopeAndUserId(String name, TemplateScopeEnum scope, Long userId);

    @Query(value = "SELECT t.* FROM \"templates\" t "
            // @SoftDelete 的过滤 JPQL 会自动带上，native 必须手写（2026-12-10 修复：漏带导致已删模板复现于列表）
            + "WHERE (t.deleted = false) "
            + "AND (t.scope IN (:sharedScopes) OR (t.scope = :ownedScope AND t.user_id = CAST(:userId AS bigint))) "
            + "AND (CAST(:keyword AS text) IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) "
            + "OR LOWER(COALESCE(t.description, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%'))) "
            + "AND (CAST(:protocol AS text) IS NULL OR t.\"protocol\" = CAST(:protocol AS text)) "
            + "AND (CAST(:category AS text) IS NULL OR LOWER(t.category) = LOWER(CAST(:category AS text))) "
            + "AND (CAST(:scope AS text) IS NULL OR t.scope = CAST(:scope AS text))",
            nativeQuery = true)
    Page<TemplateEntity> findPage(@Param("sharedScopes") List<String> sharedScopes,
                                  @Param("ownedScope") String ownedScope,
                                  @Param("userId") Long userId,
                                  @Param("keyword") String keyword,
                                  @Param("protocol") String protocol,
                                  @Param("category") String category,
                                  @Param("scope") String scope,
                                  Pageable pageable);
}
