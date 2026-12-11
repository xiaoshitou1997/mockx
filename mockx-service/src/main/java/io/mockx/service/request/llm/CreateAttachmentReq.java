package io.mockx.service.request.llm;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;


@Data
@Schema(description = "登记附件元数据的请求体")
public class CreateAttachmentReq {
    @NotBlank(message = "{validation.attachment.name.notBlank}")
    @Size(max = 128, message = "{validation.attachment.name.size}")
    @Schema(description = "附件文件名，必填，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;
    @Size(max = 255, message = "{validation.attachment.contentType.size}")
    @Schema(description = "附件 MIME 类型，可选，最长 255 字符，缺省按二进制流处理")
    private String contentType;
    @NotNull(message = "{validation.attachment.sizeBytes.notNull}")
    @Schema(description = "附件大小，单位字节，必填", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long sizeBytes;
}
