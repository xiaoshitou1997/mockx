package io.mockx.service.response.llm;

import io.mockx.service.enums.AttachmentParseStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;


@Data
@AllArgsConstructor
@Schema(description = "当前用户视角的附件行，含所属服务名称与解析状态")
public class ListUserAttachmentResponseItem {
    @Schema(description = "附件主键")
    private Long id;
    @Schema(description = "所属服务主键")
    private Long serverId;
    @Schema(description = "所属服务名称")
    private String serverName;
    @Schema(description = "附件文件名")
    private String name;
    @Schema(description = "附件 MIME 类型，如 application/pdf")
    private String contentType;
    @Schema(description = "附件大小，单位字节")
    private Long sizeBytes;
    @Schema(description = "附件解析状态，可选值 PENDING/PARSING/READY/FAILED")
    private AttachmentParseStatusEnum parseStatus;
    @Schema(description = "附件创建时间")
    private Instant createdAt;
    @Schema(description = "附件最近更新时间")
    private Instant updatedAt;
}
