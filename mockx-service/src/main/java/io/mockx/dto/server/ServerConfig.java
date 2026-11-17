package io.mockx.dto.server;

import io.mockx.enums.ServerEnvironment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ServerConfig {
    private String name;
    private String description;
    private ServerEnvironment environment;
    private List<String> tags;
    private String protocol;
    private String host;
    private Integer port;
    private Boolean tlsEnabled;
    private String panelsJson;
}
