package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "导出模板定义响应载体：字段即模板完整定义（继承导入/导出共用文档结构，可直接用于导入）")
@Data
@EqualsAndHashCode(callSuper = true)
public class ExportTemplateResponse extends ServerTemplate {
}
