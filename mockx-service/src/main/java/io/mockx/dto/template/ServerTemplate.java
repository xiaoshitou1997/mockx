package io.mockx.dto.template;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Serialized JSON form of a template: used by seed file loading, import/export and AI generation.
 * Decoupled from entities; TemplateService persists it on instantiation.
 */
@Data
public class ServerTemplate {

    @NotBlank(message = "{validation.template.name.notBlank}")
    @Size(max = 100, message = "{validation.template.name.size}")
    private String name;

    @Size(max = 500, message = "{validation.template.description.size}")
    private String description;

    @NotBlank(message = "{validation.template.protocol.notBlank}")
    private String protocol;

    @Size(max = 50, message = "{validation.template.category.size}")
    private String category;

    @Size(max = 20, message = "{validation.template.version.size}")
    private String version;

    @Size(max = 255, message = "{validation.template.host.size}")
    private String host;

    @NotNull(message = "{validation.template.port.notNull}")
    private Integer port;

    @Valid
    private List<EndpointTemplate> endpoints = new ArrayList<>();

    @Valid
    private List<PanelTemplate> panels = new ArrayList<>();
}
