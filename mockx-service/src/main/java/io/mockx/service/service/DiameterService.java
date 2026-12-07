package io.mockx.service.service;

import io.mockx.service.response.diameter.GetDiameterDictionaryResponse;
import io.mockx.service.response.diameter.AvpDefinition;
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
    public GetDiameterDictionaryResponse getDictionary() {
        return new GetDiameterDictionaryResponse(definitionRepository.findAllByOrderByCodeAscVendorIdAsc().stream()
                .map(this::toResponse)
                .toList());
    }

    private AvpDefinition toResponse(DiameterAvpDefinitionEntity entity) {
        return new AvpDefinition(entity.getName(), entity.getCode(), entity.getType().name(), entity.getVendorId());
    }
}