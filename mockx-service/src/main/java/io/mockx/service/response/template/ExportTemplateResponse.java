package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.template.ServerTemplate;

@Schema(description = "导出模板定义响应载体，字段承载模板完整定义文档")
@Data
@AllArgsConstructor
public class ExportTemplateResponse {
    @Schema(description = "模板完整定义（导出文档结构，可直接用于导入）")
    private ServerTemplate template;
}
