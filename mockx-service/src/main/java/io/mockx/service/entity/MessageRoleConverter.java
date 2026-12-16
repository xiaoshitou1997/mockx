package io.mockx.service.entity;

import io.mockx.service.entity.enums.MessageRoleEnum;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;


@Converter
public class MessageRoleConverter implements AttributeConverter<MessageRoleEnum, String> {

    @Override
    public String convertToDatabaseColumn(MessageRoleEnum attribute) {
        return attribute == null ? null : attribute.wireValue();
    }

    @Override
    public MessageRoleEnum convertToEntityAttribute(String dbData) {
        return dbData == null ? null : MessageRoleEnum.fromWire(dbData);
    }
}
