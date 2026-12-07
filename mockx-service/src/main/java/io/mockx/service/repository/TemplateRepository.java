package io.mockx.service.repository;

import io.mockx.service.entity.TemplateEntity;
import io.mockx.service.enums.ProtocolEnum;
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

    @Query("SELECT t FROM TemplateEntity t "
            + "WHERE (t.scope IN :sharedScopes OR (t.scope = :ownedScope AND t.userId = :userId)) "
            + "AND (:keyword IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', :keyword, '%')) "
            + "OR LOWER(COALESCE(t.description, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))) "
            + "AND (:protocol IS NULL OR t.protocol = :protocol) "
            + "AND (:category IS NULL OR LOWER(t.category) = LOWER(:category)) "
            + "AND (:scope IS NULL OR t.scope = :scope)")
    Page<TemplateEntity> findPage(@Param("sharedScopes") List<TemplateScopeEnum> sharedScopes,
                                  @Param("ownedScope") TemplateScopeEnum ownedScope,
                                  @Param("userId") Long userId,
                                  @Param("keyword") String keyword,
                                  @Param("protocol") ProtocolEnum protocol,
                                  @Param("category") String category,
                                  @Param("scope") TemplateScopeEnum scope,
                                  Pageable pageable);
}
