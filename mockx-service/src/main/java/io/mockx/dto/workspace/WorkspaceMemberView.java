package io.mockx.dto.workspace;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class WorkspaceMemberView {
    private Long userId;
    private String username;
    private String name;
    private String role;
}
