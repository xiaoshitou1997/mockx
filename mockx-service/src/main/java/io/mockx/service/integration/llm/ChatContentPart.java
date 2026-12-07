package io.mockx.service.integration.llm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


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
