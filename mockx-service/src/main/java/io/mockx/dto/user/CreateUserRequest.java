package io.mockx.dto.user;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateUserRequest {
    @NotBlank(message = "{validation.user.username.notBlank}")
    @Size(min = 3, max = 64, message = "{validation.user.username.size}")
    private String username;

    @NotBlank(message = "{validation.user.password.notBlank}")
    @Size(min = 6, max = 64, message = "{validation.user.password.size}")
    private String password;

    private String name;
    private String role;
}
