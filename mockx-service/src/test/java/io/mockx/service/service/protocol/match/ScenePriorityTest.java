package io.mockx.service.service.protocol.match;

import io.mockx.service.entity.SceneEntity;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.match.SceneSelection;
import io.mockx.service.service.protocol.match.SceneResolver;

class ScenePriorityTest {

    @Test
    void higherPriorityWinsOverIdOrder() {
        SceneEntity low = scene(1L, 0, Collections.emptyMap());
        SceneEntity high = scene(2L, 10, Collections.emptyMap());
        SceneSelection result = SceneResolver.resolve(Arrays.asList(low, high), Collections.emptyMap());
        assertThat(result.getScene().getId()).as("priority=10 should win over priority=0").isEqualTo(2L);
    }

    @Test
    void samePriorityFallsBackToIdAsc() {
        SceneEntity first = scene(1L, 5, Collections.emptyMap());
        SceneEntity second = scene(2L, 5, Collections.emptyMap());
        SceneSelection result = SceneResolver.resolve(Arrays.asList(second, first), Collections.emptyMap());
        assertThat(result.getScene().getId()).as("same priority falls back to id ASC").isEqualTo(1L);
    }

    @Test
    void nullPriorityTreatedAsZero() {
        SceneEntity nullPrio = scene(1L, null, Collections.emptyMap());
        SceneEntity zero = scene(2L, 0, Collections.emptyMap());
        SceneSelection result = SceneResolver.resolve(Arrays.asList(nullPrio, zero), Collections.emptyMap());
        assertThat(result.getScene().getId()).as("null priority is treated as 0, id ASC").isEqualTo(1L);
    }

    private SceneEntity scene(long id, Integer priority, Map<String, Object> condition) {
        SceneEntity s = new SceneEntity();
        s.setId(id);
        s.setPriority(priority);
        s.setCondition(condition);
        return s;
    }
}
