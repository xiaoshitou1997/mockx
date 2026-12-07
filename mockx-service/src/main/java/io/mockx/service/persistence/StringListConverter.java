package io.mockx.service.persistence;

import tools.jackson.core.type.TypeReference;
import io.mockx.common.util.JsonUtils;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


@Converter
public class StringListConverter implements AttributeConverter<List<String>, String> {

    @Override
    public String convertToDatabaseColumn(List<String> attribute) {
        return attribute == null ? null : JsonUtils.write(attribute);
    }

    @Override
    public List<String> convertToEntityAttribute(String dbData) {
        List<String> values = JsonUtils.read(dbData, new TypeReference<List<String>>() {
        });
        return values == null ? Collections.emptyList() : new ArrayList<>(values);
    }
}
