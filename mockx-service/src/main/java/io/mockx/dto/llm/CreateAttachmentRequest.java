package io.mockx.dto.llm;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Data
public class CreateAttachmentRequest {
    @NotBlank(message = "{validation.attachment.name.notBlank}")
    private String name;
    @NotBlank(message = "{validation.attachment.objectKey.notBlank}")
    private String objectKey;
    private String contentType;
    @NotNull(message = "{validation.attachment.sizeBytes.notNull}")
    private Long sizeBytes;
}
