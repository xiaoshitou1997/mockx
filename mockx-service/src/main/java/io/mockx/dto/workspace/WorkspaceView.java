package io.mockx.dto.workspace;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class WorkspaceView {
    private Long id;
    private String name;
    private String role;
}
