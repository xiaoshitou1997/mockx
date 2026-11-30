package io.mockx.repository;

import io.mockx.config.JpaAuditingConfig;

import io.mockx.entity.TemplateEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.TemplateScope;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@Import(JpaAuditingConfig.class)
class TemplateRepositoryTest {

    @Autowired
    private TemplateRepository templateRepository;

    @Test
    void findPageFiltersVisibleTemplatesBeforePagination() {
        save("Billing API", "system template", Protocol.HTTP, "web", TemplateScope.SYSTEM, null);
        save("Personal API", "billing workflow", Protocol.HTTP, "web", TemplateScope.USER, 7L);
        save("Other API", "billing workflow", Protocol.HTTP, "web", TemplateScope.USER, 8L);
        save("Billing CoAP", "system template", Protocol.COAP, "iot", TemplateScope.SYSTEM, null);

        var firstPage = templateRepository.findPage(
                Collections.singletonList(TemplateScope.SYSTEM), TemplateScope.USER, 7L,
                "billing", Protocol.HTTP, "web", null, PageRequest.of(0, 1));

        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getContent().size()).isEqualTo(1);

        var personal = templateRepository.findPage(
                Collections.singletonList(TemplateScope.SYSTEM), TemplateScope.USER, 7L,
                "billing", Protocol.HTTP, "web", TemplateScope.USER, PageRequest.of(0, 10));

        assertThat(personal.getTotalElements()).isEqualTo(1);
        assertThat(personal.getContent().get(0).getName()).isEqualTo("Personal API");
    }

    private void save(String name, String description, Protocol protocol, String category,
                      TemplateScope scope, Long userId) {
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
