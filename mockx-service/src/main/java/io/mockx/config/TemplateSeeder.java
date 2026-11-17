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

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.InputStream;

/**
 * 启动时加载 classpath:templates/*.json 作为 SYSTEM 作用域内置模板（按 name upsert）。
 * 新版本内置模板会覆盖旧版本，用户实例化出的 Server 不受影响（克隆语义）。
 */
@Component
public class TemplateSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TemplateSeeder.class);
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final TemplateService templateService;

    public TemplateSeeder(TemplateService templateService) {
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
                    ServerTemplate dto = MAPPER.readValue(in, ServerTemplate.class);
                    templateService.upsertBuiltin(dto);
                    count++;
                } catch (Exception e) {
                    log.warn("加载模板失败 {}: {}", resource.getFilename(), e.getMessage());
                }
            }
            if (count > 0) log.info("已加载 {} 个内置模板", count);
        } catch (Exception e) {
            log.warn("扫描内置模板目录失败: {}", e.getMessage());
        }
    }
}
