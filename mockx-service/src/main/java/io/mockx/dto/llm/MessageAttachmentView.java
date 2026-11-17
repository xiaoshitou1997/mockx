package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class MessageAttachmentView {
    private Long id;
    private String name;
    private String contentType;
    private Long sizeBytes;
}
