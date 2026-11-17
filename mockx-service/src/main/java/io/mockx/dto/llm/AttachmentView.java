package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AttachmentView {
    private Long id;
    private Long serverId;
    private String name;
    private String objectKey;
    private String contentType;
    private Long sizeBytes;
}
