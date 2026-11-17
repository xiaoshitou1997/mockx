package io.mockx.repository;

import io.mockx.entity.TemplateSceneEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TemplateSceneRepository extends JpaRepository<TemplateSceneEntity, Long> {

    List<TemplateSceneEntity> findByTemplateEndpointIdOrderBySortOrderAscIdAsc(Long templateEndpointId);

    void deleteByTemplateEndpointId(Long templateEndpointId);
}
