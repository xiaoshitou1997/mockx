package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "模板实例化或导入的结果，返回新建对象的 ID")
@Data
@AllArgsConstructor
public class InstantiateTemplateResponse {
    @Schema(description = "实例化生成的 Server ID，或导入生成的模板 ID")
    private Long serverId;
}
