package io.mockx.common.web;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "参数校验失败的字段级明细")
@Data
@AllArgsConstructor
public class ParamErrorDetail {

    @Schema(description = "校验失败的字段或参数名")
    private String field;
    @Schema(description = "按请求 locale 渲染的校验失败说明")
    private String message;
}
