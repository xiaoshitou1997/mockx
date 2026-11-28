package io.mockx.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** OIDC 一次性码换会话请求：码由后端授权码流程成功后签发（60s 单次有效）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OidcExchangeRequest {

    @NotBlank(message = "{validation.oidcExchange.code.notBlank}")
    @Size(max = 128, message = "{validation.oidcExchange.code.size}")
    private String code;
}
