package io.mockx.service.repository;

import io.mockx.service.entity.DiameterAvpDefinitionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;


public interface DiameterAvpDefinitionRepository extends JpaRepository<DiameterAvpDefinitionEntity, Long> {

    List<DiameterAvpDefinitionEntity> findAllByOrderByCodeAscVendorIdAsc();
}