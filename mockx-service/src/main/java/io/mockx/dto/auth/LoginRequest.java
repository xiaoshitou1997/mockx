package io.mockx.dto.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class LoginRequest {
    @NotBlank(message = "{validation.login.username.notBlank}")
    private String username;
    @NotBlank(message = "{validation.login.password.notBlank}")
    private String password;
}
