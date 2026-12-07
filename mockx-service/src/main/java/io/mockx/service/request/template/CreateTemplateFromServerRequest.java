package io.mockx.service.request.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;


@Schema(description = "由现有 Server 创建模板的请求体")
@Data
public class CreateTemplateFromServerRequest {
    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.templateFromServer.name.notBlank}")
    private String name;
    @Schema(description = "模板说明")
    private String description;
    @Schema(description = "模板分类，用于列表筛选")
    private String category;
    @Schema(description = "模板版本号")
    private String version;
}
