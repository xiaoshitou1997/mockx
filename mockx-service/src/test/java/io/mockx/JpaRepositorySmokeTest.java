package io.mockx;

import io.mockx.service.config.JpaAuditingConfig;

import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.RequestLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(JpaAuditingConfig.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".+")
class JpaRepositorySmokeTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ServerRepository serverRepository;
    @Autowired
    private EndpointRepository endpointRepository;
    @Autowired
    private SceneRepository sceneRepository;
    @Autowired
    private RequestLogRepository requestLogRepository;

    @Test
    void repositoriesCanQueryConfiguredDatabase() {
        assertThat(userRepository.count() >= 0).isTrue();
        assertThat(serverRepository.count() >= 0).isTrue();
        assertThat(endpointRepository.count() >= 0).isTrue();
        assertThat(sceneRepository.count() >= 0).isTrue();
        assertThat(requestLogRepository.count() >= 0).isTrue();
    }
}
