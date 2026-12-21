package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


@Data
@Component
@ConfigurationProperties(prefix = "mockx.app")
public class AppProperties {

    private String baseUrl;

    /** 开放自助注册的初始缺省（运行时以 system_settings.registration.enabled 行为准，无行回落本值；env MOCKX_APP_REGISTRATION_ENABLED 可覆盖）。 */
    private boolean registrationEnabled = true;
}
