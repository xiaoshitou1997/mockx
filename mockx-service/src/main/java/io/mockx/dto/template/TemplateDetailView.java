package io.mockx.dto.template;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class TemplateDetailView {
    private Long id;
    private String name;
    private String description;
    private String protocol;
    private String category;
    private String version;
    private String host;
    private Integer port;
    private String scope;
    private String source;
    private List<TemplateDetailEndpointView> endpoints;
}
