package io.mockx.util;
import org.junit.jupiter.api.BeforeAll;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.mockx.util.JsonUtils;
import io.mockx.util.MatchUtils;

import io.mockx.dto.llm.MockPlanSceneValidation;
import io.mockx.dto.llm.MockPlanValidation;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression cases for two defects found during functional testing (2026-09):
 * 1. MockPlanValidation/MockPlanSceneValidation lacked @NoArgsConstructor, causing /mock-plans/{id}/validate to return 500;
 * 2. page size=0 was passed straight through to PageRequest.of, causing an IllegalArgumentException and a 500 on list endpoints.
 */
class PageAndValidationFixTest {
    @BeforeAll
    static void initMappers() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }


    @Test
    void mockPlanValidationDeserializesFromStoredJson() {
        MockPlanValidation v = JsonUtils.read("{\"status\":\"NOT_RUN\",\"scenes\":[]}", MockPlanValidation.class);
        assertEquals("NOT_RUN", v.getStatus());
        assertTrue(v.getScenes().isEmpty());

        MockPlanValidation withScene = JsonUtils.read(
                "{\"status\":\"RUN\",\"scenes\":[{\"endpoint\":\"/health\",\"scene\":\"default\","
                        + "\"status\":\"PASS\",\"expectedStatus\":200,\"actualStatus\":200,\"bodyMatches\":true}]}",
                MockPlanValidation.class);
        assertEquals(1, withScene.getScenes().size());
        assertEquals("PASS", withScene.getScenes().get(0).getStatus());
    }

    @Test
    void mockPlanValidationRoundTripsThroughJsonUtils() {
        MockPlanValidation original = new MockPlanValidation("RUN",
                Collections.singletonList(new MockPlanSceneValidation(
                        "/health", "default", "PASS", 200, 200, true)));
        MockPlanValidation restored = JsonUtils.read(JsonUtils.write(original), MockPlanValidation.class);
        assertEquals(original.getStatus(), restored.getStatus());
        assertEquals(original.getScenes().size(), restored.getScenes().size());
    }

    @Test
    void pageUtilsClampsZeroAndNegativeSize() {
        Pageable zero = PageUtils.of(1, 0, Sort.by("id"));
        assertEquals(0, zero.getPageNumber());
        assertEquals(1, zero.getPageSize());

        Pageable negative = PageUtils.of(-5, -1, Sort.by("id"));
        assertEquals(0, negative.getPageNumber());
        assertEquals(1, negative.getPageSize());

        Pageable normal = PageUtils.of(3, 20, Sort.by("id"));
        assertEquals(2, normal.getPageNumber());
        assertEquals(20, normal.getPageSize());
    }
}
