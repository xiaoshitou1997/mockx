package io.mockx.dto.llm;

import io.mockx.util.JsonUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 回归用例（2026-09 功能测试发现的 vision 缺陷）：
 * 图片 content part 必须序列化为 OpenAI 形状 {"type":"image_url","image_url":{"url":"..."}}，
 * 而不是 {"type":"image_url","imageUrl":"..."}（上游/litellm 会 KeyError 'image_url'）。
 */
class ChatContentPartShapeTest {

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
