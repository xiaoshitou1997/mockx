package io.mockx.config;

import io.mockx.dto.template.ServerTemplate;
import io.mockx.service.TemplateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.InputStream;

/**
 * Loads classpath:templates/*.json at startup as SYSTEM-scope built-in templates (upsert by name).
 * Newer built-in templates overwrite older ones; Servers instantiated by users are unaffected (clone semantics).
 */
@Component
public class TemplateSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TemplateSeeder.class);
    private final ObjectMapper mapper;
    private final TemplateService templateService;

    public TemplateSeeder(ObjectMapper objectMapper, TemplateService templateService) {
        this.mapper = objectMapper;
        this.templateService = templateService;
    }

    @Override
    public void run(ApplicationArguments args) {
        ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        try {
            Resource[] resources = resolver.getResources("classpath:templates/*.json");
            int count = 0;
            for (Resource resource : resources) {
                try (InputStream in = resource.getInputStream()) {
                    ServerTemplate dto = mapper.readValue(in, ServerTemplate.class);
                    templateService.upsertBuiltin(dto);
                    count++;
                } catch (Exception e) {
                    log.warn("Failed to load template {}: {}", resource.getFilename(), e.getMessage());
                }
            }
            if (count > 0) log.info("Loaded {} built-in templates", count);
        } catch (Exception e) {
            log.warn("Failed to scan built-in template directory: {}", e.getMessage());
        }
    }
}
