package io.mockx.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final CorsProperties properties;

    public WebConfig(CorsProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        List<String> origins = properties.getAllowedOrigins();
        // Only an explicit whitelist grants cross-origin access: empty by default = no CORS mapping registered
        // (same-origin deployments are handled via nginx / dev proxy).
        // Do not use allowedOriginPatterns to echo wildcards, avoiding * combined with allowCredentials(true).
        if (origins == null || origins.isEmpty()) {
            return;
        }
        if (origins.contains("*")) {
            throw new IllegalStateException("MOCKX_CORS_ALLOWED_ORIGINS must not be *: list allowed origins explicitly");
        }
        registry.addMapping("/api/**")
                .allowedOrigins(origins.toArray(new String[0]))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true);
    }
}
