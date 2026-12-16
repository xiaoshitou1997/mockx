package io.mockx.service.config;

import io.mockx.service.service.protocol.diameter.codec.AvpDictionary;
import io.mockx.service.repository.DiameterAvpDefinitionRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


@Configuration
public class DiameterDictionaryConfig {

    @Bean
    public AvpDictionary avpDictionary(DiameterAvpDefinitionRepository definitionRepository) {
        return new AvpDictionary(definitionRepository.findAll().stream()
                .map(entity -> new AvpDictionary.Def(entity.getName(), entity.getCode(),
                        entity.getVendorId(), entity.getType()))
                .toList());
    }
}