package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
class AttachmentReceipt {

    private Long id;
    private Long serverId;
    private String name;
    private String objectKey;
    private String contentType;
    private Long sizeBytes;
}
