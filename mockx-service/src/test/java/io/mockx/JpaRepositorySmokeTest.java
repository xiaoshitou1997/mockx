package io.mockx;

import io.mockx.config.JpaAuditingConfig;

import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.UserRepository;
import io.mockx.repository.RequestLogRepository;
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
