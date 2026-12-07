package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "由 Server 创建模板响应载体")
@Data
@AllArgsConstructor
public class CreateTemplateFromServerResponse {
    @Schema(description = "创建生成的模板 ID")
    private Long templateId;
}
