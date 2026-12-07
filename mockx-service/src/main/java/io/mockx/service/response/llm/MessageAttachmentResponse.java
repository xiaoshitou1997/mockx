package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;


@Data
@AllArgsConstructor
@Schema(description = "消息附带的附件摘要")
public class MessageAttachmentResponse {
    @Schema(description = "附件主键")
    private Long id;
    @Schema(description = "附件文件名")
    private String name;
    @Schema(description = "附件 MIME 类型，如 application/pdf")
    private String contentType;
    @Schema(description = "附件大小，单位字节")
    private Long sizeBytes;
}
