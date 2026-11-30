package io.mockx.repository;

import io.mockx.entity.TemplateEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.TemplateScope;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TemplateRepository extends JpaRepository<TemplateEntity, Long> {

    int MAX_TEMPLATE_ROWS = 200;

    List<TemplateEntity> findByScope(TemplateScope scope);

    List<TemplateEntity> findTop200ByScope(TemplateScope scope);

    List<TemplateEntity> findByScopeAndWorkspaceId(TemplateScope scope, Long workspaceId);

    List<TemplateEntity> findTop200ByScopeAndWorkspaceId(TemplateScope scope, Long workspaceId);

    List<TemplateEntity> findByScopeAndUserId(TemplateScope scope, Long userId);

    List<TemplateEntity> findTop200ByScopeAndUserId(TemplateScope scope, Long userId);

    Optional<TemplateEntity> findByNameAndScope(String name, TemplateScope scope);

    @Query("SELECT t FROM TemplateEntity t "
            + "WHERE (t.scope IN :sharedScopes OR (t.scope = :ownedScope AND t.userId = :userId)) "
            + "AND (:keyword IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', :keyword, '%')) "
            + "OR LOWER(COALESCE(t.description, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))) "
            + "AND (:protocol IS NULL OR t.protocol = :protocol) "
            + "AND (:category IS NULL OR LOWER(t.category) = LOWER(:category)) "
            + "AND (:scope IS NULL OR t.scope = :scope)")
    Page<TemplateEntity> findPage(@Param("sharedScopes") List<TemplateScope> sharedScopes,
                                  @Param("ownedScope") TemplateScope ownedScope,
                                  @Param("userId") Long userId,
                                  @Param("keyword") String keyword,
                                  @Param("protocol") Protocol protocol,
                                  @Param("category") String category,
                                  @Param("scope") TemplateScope scope,
                                  Pageable pageable);
}
