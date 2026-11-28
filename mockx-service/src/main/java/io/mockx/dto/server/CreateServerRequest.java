package io.mockx.dto.server;

import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateServerRequest {
    @NotBlank(message = "{validation.server.name.notBlank}")
    private String name;
    private String description;
    private ServerEnvironment environment;
    private List<String> tags;
    @NotNull(message = "{validation.server.protocol.notNull}")
    private Protocol protocol;
    private String host;
    @NotNull(message = "{validation.server.port.notNull}")
    @Min(value = 1, message = "{validation.server.port.min}")
    @Max(value = 65535, message = "{validation.server.port.max}")
    private Integer port;
    private boolean tlsEnabled;
    private String certPem;
    private String keyPem;
}
