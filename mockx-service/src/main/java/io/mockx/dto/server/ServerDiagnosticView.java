package io.mockx.dto.server;

import io.mockx.enums.DiagnosticAction;
import io.mockx.enums.DiagnosticSeverity;
import io.mockx.enums.ServerDiagnosticCode;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ServerDiagnosticView {
    private ServerDiagnosticCode code;
    private DiagnosticSeverity severity;
    private DiagnosticAction action;
}
