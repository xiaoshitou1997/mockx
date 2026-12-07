package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


/**
 * 登记附件响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "登记附件响应载体")
@Data
@AllArgsConstructor
public class CreateAttachmentResponse {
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

    public CreateAttachmentResponse(ListAttachmentResponseItem attachment) {
        this.id = attachment.getId();
        this.serverId = attachment.getServerId();
        this.name = attachment.getName();
        this.objectKey = attachment.getObjectKey();
        this.contentType = attachment.getContentType();
        this.sizeBytes = attachment.getSizeBytes();
    }
}
