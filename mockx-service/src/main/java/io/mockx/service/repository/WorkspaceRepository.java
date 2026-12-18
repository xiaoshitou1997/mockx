package io.mockx.service.repository;

import io.mockx.service.entity.WorkspaceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;


public interface WorkspaceRepository extends JpaRepository<WorkspaceEntity, Long> {

    @org.springframework.data.jpa.repository.Query("select w from WorkspaceEntity w "
            + "where lower(w.name) like lower(concat('%', :keyword, '%')) order by w.id desc")
    org.springframework.data.domain.Page<WorkspaceEntity> searchByKeyword(@org.springframework.data.repository.query.Param("keyword") String keyword,
                                                                          org.springframework.data.domain.Pageable pageable);

    int MAX_WORKSPACE_ROWS = 200;

    List<WorkspaceEntity> findByUserId(Long userId);

    List<WorkspaceEntity> findTop200ByUserId(Long userId);
}
