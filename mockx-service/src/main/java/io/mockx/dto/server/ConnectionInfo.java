package io.mockx.dto.server;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ConnectionInfo {
    private String protocol;
    private String host;
    private Integer port;
    private boolean tlsEnabled;
    private String example;
}
