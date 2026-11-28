package io.mockx.dto.user;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Size;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateUserRequest {
    @Size(max = 64, message = "{validation.user.name.size}")
    private String name;

    @Size(max = 64, message = "{validation.user.role.size}")
    private String role;
}
