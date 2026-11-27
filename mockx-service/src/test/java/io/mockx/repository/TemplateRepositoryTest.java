package io.mockx.repository;

import io.mockx.entity.TemplateEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.TemplateScope;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.globally_quoted_identifiers=true"
})
class TemplateRepositoryTest {

    @Autowired
    private TemplateRepository templateRepository;

    @Test
    void findPageFiltersVisibleTemplatesBeforePagination() {
        save("Billing API", "system template", Protocol.HTTP, "web", TemplateScope.SYSTEM, null);
        save("Personal API", "billing workflow", Protocol.HTTP, "web", TemplateScope.USER, 7L);
        save("Other API", "billing workflow", Protocol.HTTP, "web", TemplateScope.USER, 8L);
        save("Billing CoAP", "system template", Protocol.COAP, "iot", TemplateScope.SYSTEM, null);

        Page<TemplateEntity> firstPage = templateRepository.findPage(
                Collections.singletonList(TemplateScope.SYSTEM), TemplateScope.USER, 7L,
                "billing", Protocol.HTTP, "web", null, PageRequest.of(0, 1));

        assertEquals(2, firstPage.getTotalElements());
        assertEquals(1, firstPage.getContent().size());

        Page<TemplateEntity> personal = templateRepository.findPage(
                Collections.singletonList(TemplateScope.SYSTEM), TemplateScope.USER, 7L,
                "billing", Protocol.HTTP, "web", TemplateScope.USER, PageRequest.of(0, 10));

        assertEquals(1, personal.getTotalElements());
        assertEquals("Personal API", personal.getContent().get(0).getName());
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
