package io.mockx.service.entity;

import io.mockx.service.entity.enums.AvpTypeEnum;
import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import io.mockx.service.entity.BaseEntity;


@Getter
@Setter
@Entity
@Table(name = "diameter_avp_definitions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_diameter_avp_definitions_code_vendor", columnNames = {"code", "vendor_id"}),
        @UniqueConstraint(name = "uk_diameter_avp_definitions_name", columnNames = "name")
})
public class DiameterAvpDefinitionEntity extends BaseEntity {

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "code", nullable = false)
    private Integer code;

    @Column(name = "vendor_id", nullable = false)
    private Long vendorId = 0L;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private AvpTypeEnum type;
}