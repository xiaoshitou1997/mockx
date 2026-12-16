package io.mockx.service.dto.llm;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;

import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.integration.llm.ChatContentPart;

class ChatContentPartShapeTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Test
    void imagePartSerializesAsNestedImageUrlObject() {
        String json = JsonUtils.write(new ChatContentPart("image_url", null,
                "data:image/png;base64,AAAA"));
        assertThat(json.contains("\"image_url\":{\"url\":\"data:image/png;base64,AAAA\"}")).as("image part 形状错误: " + json).isTrue();
        assertThat(json.contains("\"imageUrl\"")).as("不得出现 camelCase imageUrl: " + json).isFalse();
        assertThat(json.contains("\"text\"")).as("空 text 应被 NON_NULL 省略: " + json).isFalse();
    }

    @Test
    void textPartSerializesWithTextOnly() {
        String json = JsonUtils.write(new ChatContentPart("text", "hello", null));
        assertThat(json.contains("\"text\":\"hello\"")).as("text part 形状错误: " + json).isTrue();
        assertThat(json.contains("image_url")).as("text part 不应带 image_url: " + json).isFalse();
    }

    @Test
    void imageUrlObjectHoldsUrl() {
        ChatContentPart part = new ChatContentPart("image_url", null, "data:image/jpeg;base64,BBBB");
        assertThat(part.getImageUrl().getUrl()).isEqualTo("data:image/jpeg;base64,BBBB");
    }
}
