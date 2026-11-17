package io.mockx.dto.role;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class RoleView {
    private Long id;
    private String name;
    private String description;
    private Boolean system;
    private List<String> permissions;
}
