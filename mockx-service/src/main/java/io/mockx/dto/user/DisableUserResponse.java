package io.mockx.dto.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "禁用用户响应载体")
@Data
@AllArgsConstructor
public class DisableUserResponse {
    @Schema(description = "禁用后的用户视图")
    private ListUserRow user;
}
