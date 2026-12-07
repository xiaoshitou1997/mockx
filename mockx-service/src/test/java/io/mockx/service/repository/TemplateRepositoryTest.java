package io.mockx.service.repository;

import io.mockx.service.config.JpaAuditingConfig;

import io.mockx.service.entity.TemplateEntity;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.TemplateScopeEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.repository.TemplateRepository;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@Import(JpaAuditingConfig.class)
class TemplateRepositoryTest {

    @Autowired
    private TemplateRepository templateRepository;

    @Test
    void findPageFiltersVisibleTemplatesBeforePagination() {
        save("Billing API", "system template", ProtocolEnum.HTTP, "web", TemplateScopeEnum.SYSTEM, null);
        save("Personal API", "billing workflow", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER, 7L);
        save("Other API", "billing workflow", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER, 8L);
        save("Billing CoAP", "system template", ProtocolEnum.COAP, "iot", TemplateScopeEnum.SYSTEM, null);

        var firstPage = templateRepository.findPage(
                Collections.singletonList(TemplateScopeEnum.SYSTEM), TemplateScopeEnum.USER, 7L,
                "billing", ProtocolEnum.HTTP, "web", null, PageRequest.of(0, 1));

        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getContent().size()).isEqualTo(1);

        var personal = templateRepository.findPage(
                Collections.singletonList(TemplateScopeEnum.SYSTEM), TemplateScopeEnum.USER, 7L,
                "billing", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER, PageRequest.of(0, 10));

        assertThat(personal.getTotalElements()).isEqualTo(1);
        assertThat(personal.getContent().get(0).getName()).isEqualTo("Personal API");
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
