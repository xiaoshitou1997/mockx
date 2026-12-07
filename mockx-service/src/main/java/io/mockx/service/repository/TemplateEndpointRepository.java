package io.mockx.service.repository;

import io.mockx.service.entity.TemplateEndpointEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;


public interface TemplateEndpointRepository extends JpaRepository<TemplateEndpointEntity, Long> {

    int MAX_TEMPLATE_ENDPOINT_ROWS = 200;

    List<TemplateEndpointEntity> findByTemplateIdOrderBySortOrderAscIdAsc(Long templateId);

    List<TemplateEndpointEntity> findTop200ByTemplateIdOrderBySortOrderAscIdAsc(Long templateId);

    List<TemplateEndpointEntity> findByTemplateIdInOrderBySortOrderAscIdAsc(Collection<Long> templateIds);

    void deleteByTemplateId(Long templateId);
}
