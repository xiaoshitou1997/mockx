package io.mockx.service.service;

import io.mockx.service.response.diameter.AvpDefinitionResponse;
import io.mockx.service.entity.DiameterAvpDefinitionEntity;
import io.mockx.service.repository.DiameterAvpDefinitionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


@Service
public class DiameterService {

    private final DiameterAvpDefinitionRepository definitionRepository;

    public DiameterService(DiameterAvpDefinitionRepository definitionRepository) {
        this.definitionRepository = definitionRepository;
    }

    @Transactional(readOnly = true)
    public List<AvpDefinitionResponse> dictionary() {
        return definitionRepository.findAllByOrderByCodeAscVendorIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    private AvpDefinitionResponse toResponse(DiameterAvpDefinitionEntity entity) {
        return new AvpDefinitionResponse(entity.getName(), entity.getCode(), entity.getType().name(), entity.getVendorId());
    }
}