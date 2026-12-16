package io.mockx.service.repository;

import io.mockx.service.config.JpaAuditingConfig;

import io.mockx.service.entity.TemplateEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.TemplateScopeEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.repository.TemplateRepository;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaAuditingConfig.class)
class TemplateRepositoryTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void registerPostgresDataProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private TemplateRepository templateRepository;

    @Test
    void findPageFiltersVisibleTemplatesBeforePagination() {
        save("Billing API", "system template", ProtocolEnum.HTTP, "web", TemplateScopeEnum.SYSTEM, null);
        save("Personal API", "billing workflow", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER, 7L);
        save("Other API", "billing workflow", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER, 8L);
        save("Billing CoAP", "system template", ProtocolEnum.COAP, "iot", TemplateScopeEnum.SYSTEM, null);

        var firstPage = templateRepository.findPage(
                Collections.singletonList(TemplateScopeEnum.SYSTEM.name()), TemplateScopeEnum.USER.name(), 7L,
                "billing", ProtocolEnum.HTTP.name(), "web", null, PageRequest.of(0, 1));

        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getContent().size()).isEqualTo(1);

        var personal = templateRepository.findPage(
                Collections.singletonList(TemplateScopeEnum.SYSTEM.name()), TemplateScopeEnum.USER.name(), 7L,
                "billing", ProtocolEnum.HTTP.name(), "web", TemplateScopeEnum.USER.name(), PageRequest.of(0, 10));

        assertThat(personal.getTotalElements()).isEqualTo(1);
        assertThat(personal.getContent().get(0).getName()).isEqualTo("Personal API");
    }

    @Test
    void findsSameNamedPersonalTemplateByOwner() {
        save("shared name", "first", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER, 7L);
        save("shared name", "second", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER, 8L);

        assertThat(templateRepository.findByNameAndScopeAndUserId("shared name", TemplateScopeEnum.USER, 7L))
                .get().extracting(TemplateEntity::getDescription).isEqualTo("first");
        assertThat(templateRepository.findByNameAndScopeAndUserId("shared name", TemplateScopeEnum.USER, 8L))
                .get().extracting(TemplateEntity::getDescription).isEqualTo("second");
        assertThat(templateRepository.findByNameAndScopeAndUserId("shared name", TemplateScopeEnum.USER, 9L))
                .isEmpty();
    }

    private void save(String name, String description, ProtocolEnum protocol, String category,
                      TemplateScopeEnum scope, Long userId) {
        TemplateEntity template = new TemplateEntity();
        template.setName(name);
        template.setDescription(description);
        template.setProtocol(protocol);
        template.setCategory(category);
        template.setScope(scope);
        template.setUserId(userId);
        templateRepository.save(template);
    }
}
