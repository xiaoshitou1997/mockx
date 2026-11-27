package io.mockx.dto.llm;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Data
public class CreateAttachmentRequest {
    @NotBlank
    private String name;
    @NotBlank
    private String objectKey;
    private String contentType;
    @NotNull
    private Long sizeBytes;
}
