package io.mockx.dto.user;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ResetPasswordRequest {
    @NotBlank(message = "{validation.password.newPassword.notBlank}")
    @Size(min = 6, max = 64, message = "{validation.password.newPassword.size}")
    private String newPassword;
}
