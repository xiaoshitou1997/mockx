package io.mockx.service.request.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


@Schema(description = "由现有 Server 创建模板的请求体")
@Data
public class CreateTemplateFromServerReq {
    @Schema(description = "模板名称，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.templateFromServer.name.notBlank}")
    @Size(max = 128, message = "{validation.template.name.size}")
    private String name;
    @Schema(description = "模板说明")
    private String description;
    @Schema(description = "模板分类，用于列表筛选，最长 50 字符")
    @Size(max = 50, message = "{validation.template.category.size}")
    private String category;
    @Schema(description = "模板版本号，最长 20 字符")
    @Size(max = 20, message = "{validation.template.version.size}")
    private String version;
}
