package io.mockx.dto.server;

import io.mockx.enums.RuntimeServerStatus;
import io.mockx.enums.ServerLimitation;
import io.mockx.enums.ServerStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class ServerHealthView {
    private ServerStatus configuredStatus;
    private RuntimeServerStatus runtimeStatus;
    private boolean consistent;
    private long endpointCount;
    private long sceneCount;
    private boolean restartRequired;
    private List<ServerLimitation> limitations;
    private List<ServerDiagnosticView> diagnostics;
}
