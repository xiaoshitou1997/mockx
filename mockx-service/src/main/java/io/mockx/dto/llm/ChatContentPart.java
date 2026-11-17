package io.mockx.dto.llm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * OpenAI 兼容的多模态 content part：
 * text 形如 {"type":"text","text":"..."}；
 * image 形如 {"type":"image_url","image_url":{"url":"data:image/png;base64,..."}}。
 * 注意：image_url 必须是对象（内含 url），且字段名须为 snake_case image_url——
 * 否则上游/litellm 解析 content["image_url"]["url"] 会失败（2026-09 功能测试发现）。
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatContentPart {
    private String type;
    private String text;
    @JsonProperty("image_url")
    private ImageUrl imageUrl;

    public ChatContentPart(String type, String text, String dataUrl) {
        this.type = type;
        this.text = text;
        this.imageUrl = dataUrl == null ? null : new ImageUrl(dataUrl);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImageUrl {
        private String url;
    }
}
