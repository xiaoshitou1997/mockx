package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.llm.ListAttachmentRow;

@Schema(description = "登记附件响应载体")
@Data
@AllArgsConstructor
public class CreateAttachmentResponse {
    @Schema(description = "登记成功的附件视图")
    private ListAttachmentRow attachment;
}
