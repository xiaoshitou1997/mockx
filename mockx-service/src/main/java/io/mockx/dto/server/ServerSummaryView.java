package io.mockx.dto.server;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ServerSummaryView {
    private Long id;
    private String name;
    private String protocol;
    private String host;
    private Integer port;
    private String status;
    private Long sourceTemplateId;
}
