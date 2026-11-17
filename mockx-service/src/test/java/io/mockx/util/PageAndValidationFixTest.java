package io.mockx.util;

import io.mockx.dto.llm.MockPlanSceneValidation;
import io.mockx.dto.llm.MockPlanValidation;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 功能测试（2026-09）发现的两个缺陷的回归用例：
 * 1. MockPlanValidation/MockPlanSceneValidation 缺 @NoArgsConstructor → /mock-plans/{id}/validate 500；
 * 2. 分页参数 size=0 直透 PageRequest.of → IllegalArgumentException → 列表接口 500。
 */
class PageAndValidationFixTest {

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
