package io.mockx.protocol.match;

import io.mockx.entity.SceneEntity;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScenePriorityTest {

    @Test
    void higherPriorityWinsOverIdOrder() {
        SceneEntity low = scene(1L, 0, Collections.emptyMap());
        SceneEntity high = scene(2L, 10, Collections.emptyMap());
        SceneSelection result = SceneSelector.select(Arrays.asList(low, high), Collections.emptyMap());
        assertEquals(2L, result.getScene().getId(), "priority=10 should win over priority=0");
    }

    @Test
    void samePriorityFallsBackToIdAsc() {
        SceneEntity first = scene(1L, 5, Collections.emptyMap());
        SceneEntity second = scene(2L, 5, Collections.emptyMap());
        SceneSelection result = SceneSelector.select(Arrays.asList(second, first), Collections.emptyMap());
        assertEquals(1L, result.getScene().getId(), "same priority falls back to id ASC");
    }

    @Test
    void nullPriorityTreatedAsZero() {
        SceneEntity nullPrio = scene(1L, null, Collections.emptyMap());
        SceneEntity zero = scene(2L, 0, Collections.emptyMap());
        SceneSelection result = SceneSelector.select(Arrays.asList(nullPrio, zero), Collections.emptyMap());
        assertEquals(1L, result.getScene().getId(), "null priority is treated as 0, id ASC");
    }

    private SceneEntity scene(long id, Integer priority, Map<String, Object> condition) {
        SceneEntity s = new SceneEntity();
        s.setId(id);
        s.setPriority(priority);
        s.setCondition(condition);
        return s;
    }
}
