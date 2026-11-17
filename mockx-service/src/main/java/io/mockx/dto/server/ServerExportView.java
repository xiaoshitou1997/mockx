package io.mockx.dto.server;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ServerExportView {
    private ServerConfig server;
    private List<EndpointExportView> endpoints;
}
