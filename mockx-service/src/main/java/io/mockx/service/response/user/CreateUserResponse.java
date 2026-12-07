package io.mockx.service.response.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.user.ListUserRow;

@Schema(description = "创建用户响应载体")
@Data
@AllArgsConstructor
public class CreateUserResponse {
    @Schema(description = "创建成功的用户视图")
    private ListUserRow user;
}
