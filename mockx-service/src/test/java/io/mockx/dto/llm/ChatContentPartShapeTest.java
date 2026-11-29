package io.mockx.dto.llm;
import org.junit.jupiter.api.BeforeAll;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import io.mockx.util.JsonUtils;
import io.mockx.util.MatchUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression case (vision defect found in 2026-09 functional testing):
 * an image content part must serialize to the OpenAI shape {"type":"image_url","image_url":{"url":"..."}} instead of {"type":"image_url","imageUrl":"..."} (upstream/litellm would KeyError on 'image_url').
 */
class ChatContentPartShapeTest {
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
    void imagePartSerializesAsNestedImageUrlObject() {
        String json = JsonUtils.write(new ChatContentPart("image_url", null,
                "data:image/png;base64,AAAA"));
        assertTrue(json.contains("\"image_url\":{\"url\":\"data:image/png;base64,AAAA\"}"),
                "image part 形状错误: " + json);
        assertFalse(json.contains("\"imageUrl\""), "不得出现 camelCase imageUrl: " + json);
        assertFalse(json.contains("\"text\""), "空 text 应被 NON_NULL 省略: " + json);
    }

    @Test
    void textPartSerializesWithTextOnly() {
        String json = JsonUtils.write(new ChatContentPart("text", "hello", null));
        assertTrue(json.contains("\"text\":\"hello\""), "text part 形状错误: " + json);
        assertFalse(json.contains("image_url"), "text part 不应带 image_url: " + json);
    }

    @Test
    void imageUrlObjectHoldsUrl() {
        ChatContentPart part = new ChatContentPart("image_url", null, "data:image/jpeg;base64,BBBB");
        assertEquals("data:image/jpeg;base64,BBBB", part.getImageUrl().getUrl());
    }
}
