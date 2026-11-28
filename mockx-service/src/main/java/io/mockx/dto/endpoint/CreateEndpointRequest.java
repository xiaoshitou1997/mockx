package io.mockx.dto.endpoint;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import io.mockx.enums.ResponseMode;

import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateEndpointRequest {
    @NotBlank(message = "{validation.endpoint.name.notBlank}")
    private String name;
    @NotNull(message = "{validation.endpoint.route.notNull}")
    private Map<String, Object> route;
    private Map<String, Object> requestSchema;
    private Map<String, Object> responseSchema;
    private ResponseMode responseMode = ResponseMode.SCENE;
    private String scriptLanguage;
    private String scriptContent;
}
