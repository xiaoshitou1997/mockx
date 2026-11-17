package io.mockx.dto.server;

import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
public class ServerView {
    private Long id;
    private String name;
    private String description;
    private ServerEnvironment environment;
    private List<String> tags;
    private Protocol protocol;
    private String host;
    private Integer port;
    private boolean tlsEnabled;
    private boolean certificateConfigured;
    private ServerStatus status;
    private boolean restartRequired;
    private Long userId;
    private String userName;
    private LocalDateTime createdAt;
}
