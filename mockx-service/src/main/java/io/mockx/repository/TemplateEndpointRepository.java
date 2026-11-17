package io.mockx.repository;

import io.mockx.entity.TemplateEndpointEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TemplateEndpointRepository extends JpaRepository<TemplateEndpointEntity, Long> {

    List<TemplateEndpointEntity> findByTemplateIdOrderBySortOrderAscIdAsc(Long templateId);

    void deleteByTemplateId(Long templateId);
}
