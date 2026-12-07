package io.mockx.service.response.dict;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "枚举字典选项载体")
@Data
@AllArgsConstructor
public class DictItem {

    @Schema(description = "枚举常量名，提交给后端的取值")
    private String value;

    @Schema(description = "按请求语言渲染后的选项显示文案")
    private String label;
}
