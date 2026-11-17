package io.mockx.dto.template;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class CreateTemplateFromServerRequest {
    @NotBlank
    private String name;
    private String description;
    private String category;
    private String version;
}
