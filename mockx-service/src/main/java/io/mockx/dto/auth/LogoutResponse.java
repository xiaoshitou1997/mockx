package io.mockx.dto.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 登出结果：OIDC 用户附带 IdP 联邦登出地址（前端清完本地态后跳转），纯本地登录为 null。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogoutResponse {

    private String oidcEndSessionUrl;
}
