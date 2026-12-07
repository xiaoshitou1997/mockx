package io.mockx.service.repository;

import io.mockx.service.entity.TemplateSceneEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;


public interface TemplateSceneRepository extends JpaRepository<TemplateSceneEntity, Long> {

    int MAX_TEMPLATE_SCENE_ROWS = 200;

    List<TemplateSceneEntity> findByTemplateEndpointIdOrderBySortOrderAscIdAsc(Long templateEndpointId);

    List<TemplateSceneEntity> findTop200ByTemplateEndpointIdOrderBySortOrderAscIdAsc(Long templateEndpointId);

    List<TemplateSceneEntity> findByTemplateEndpointIdInOrderBySortOrderAscIdAsc(Collection<Long> templateEndpointIds);

    void deleteByTemplateEndpointIdIn(Collection<Long> templateEndpointIds);
}
