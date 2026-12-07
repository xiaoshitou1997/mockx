package io.mockx.service.request.template;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import io.mockx.service.response.template.ServerTemplate;

@Schema(description = "导入模板定义请求载体，字段承载模板完整定义文档")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ImportTemplateRequest {
    @Schema(description = "待导入的模板完整定义（与导出文档结构一致）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.template.import.template.notNull}")
    @Valid
    private ServerTemplate template;
}
