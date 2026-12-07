package io.mockx.service.util;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.PageUtils;
import io.mockx.common.util.MatchUtils;

import io.mockx.service.response.llm.MockPlanSceneValidation;
import io.mockx.service.response.llm.MockPlanValidation;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class PageAndValidationFixTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Test
    void mockPlanValidationDeserializesFromStoredJson() {
        MockPlanValidation v = JsonUtils.read("{\"status\":\"NOT_RUN\",\"scenes\":[]}", MockPlanValidation.class);
        assertThat(v.getStatus()).isEqualTo("NOT_RUN");
        assertThat(v.getScenes().isEmpty()).isTrue();

        MockPlanValidation withScene = JsonUtils.read(
                "{\"status\":\"RUN\",\"scenes\":[{\"endpoint\":\"/health\",\"scene\":\"default\","
                        + "\"status\":\"PASS\",\"expectedStatus\":200,\"actualStatus\":200,\"bodyMatches\":true}]}",
                MockPlanValidation.class);
        assertThat(withScene.getScenes().size()).isEqualTo(1);
        assertThat(withScene.getScenes().get(0).getStatus()).isEqualTo("PASS");
    }

    @Test
    void mockPlanValidationRoundTripsThroughJsonUtils() {
        MockPlanValidation original = new MockPlanValidation("RUN",
                Collections.singletonList(new MockPlanSceneValidation(
                        "/health", "default", "PASS", 200, 200, true)));
        MockPlanValidation restored = JsonUtils.read(JsonUtils.write(original), MockPlanValidation.class);
        assertThat(restored.getStatus()).isEqualTo(original.getStatus());
        assertThat(restored.getScenes().size()).isEqualTo(original.getScenes().size());
    }

    @Test
    void pageUtilsClampsZeroAndNegativeSize() {
        Pageable zero = PageUtils.of(1, 0, Sort.by("id"));
        assertThat(zero.getPageNumber()).isEqualTo(0);
        assertThat(zero.getPageSize()).isEqualTo(1);

        Pageable negative = PageUtils.of(-5, -1, Sort.by("id"));
        assertThat(negative.getPageNumber()).isEqualTo(0);
        assertThat(negative.getPageSize()).isEqualTo(1);

        Pageable normal = PageUtils.of(3, 20, Sort.by("id"));
        assertThat(normal.getPageNumber()).isEqualTo(2);
        assertThat(normal.getPageSize()).isEqualTo(20);
    }
}
