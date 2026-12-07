package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "导入模板响应载体")
@Data
@AllArgsConstructor
public class ImportTemplateResponse {
    @Schema(description = "导入生成的模板 ID")
    private Long templateId;
}
