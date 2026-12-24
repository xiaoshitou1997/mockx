package io.mockx.service.request.template;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "重命名模板请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RenameTemplateReq {

    @Schema(description = "新名称，必填，1-128 字符")
    @NotBlank(message = "{validation.template.name.notBlank}")
    @Size(max = 128, message = "{validation.template.name.size}")
    private String name;
}
