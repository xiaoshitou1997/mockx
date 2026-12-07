package io.mockx.service.request.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "OIDC 授权码换令牌请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OidcExchangeRequest {

    @Schema(description = "OIDC 授权码，必填，最长 128 字符")
    @NotBlank(message = "{validation.oidcExchange.code.notBlank}")
    @Size(max = 128, message = "{validation.oidcExchange.code.size}")
    private String code;
}
