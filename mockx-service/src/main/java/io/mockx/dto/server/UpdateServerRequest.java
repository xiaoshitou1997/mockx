package io.mockx.dto.server;

import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateServerRequest {
    @NotBlank(message = "{validation.server.name.notBlank}")
    private String name;
    private String description;
    private ServerEnvironment environment;
    private List<String> tags;
    private Protocol protocol;
    private String host;
    @Min(value = 1, message = "{validation.server.port.min}")
    @Max(value = 65535, message = "{validation.server.port.max}")
    private Integer port;
    private Boolean tlsEnabled;
    private String certPem;
    private String keyPem;
}
