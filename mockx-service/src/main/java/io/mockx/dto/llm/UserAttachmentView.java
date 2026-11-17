package io.mockx.dto.llm;

import io.mockx.enums.AttachmentParseStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class UserAttachmentView {
    private Long id;
    private Long serverId;
    private String serverName;
    private String name;
    private String contentType;
    private Long sizeBytes;
    private AttachmentParseStatus parseStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
