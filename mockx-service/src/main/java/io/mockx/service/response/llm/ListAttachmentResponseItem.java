package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;


@Data
@AllArgsConstructor
@Schema(description = "服务维度下的附件行")
public class ListAttachmentResponseItem {
    @Schema(description = "附件主键")
    private Long id;
    @Schema(description = "所属服务主键")
    private Long serverId;
    @Schema(description = "附件文件名")
    private String name;
    @Schema(description = "对象存储中的键")
    private String objectKey;
    @Schema(description = "附件 MIME 类型，如 application/pdf")
    private String contentType;
    @Schema(description = "附件大小，单位字节")
    private Long sizeBytes;
}
