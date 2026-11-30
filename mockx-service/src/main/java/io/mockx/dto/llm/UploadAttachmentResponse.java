package io.mockx.dto.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "上传附件响应载体")
@Data
@AllArgsConstructor
public class UploadAttachmentResponse {
    @Schema(description = "上传成功的附件视图")
    private ListAttachmentRow attachment;
}
