package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;


@Schema(description = "管理面板表格列定义")
@Data
public class PanelColumn {
    @Schema(description = "列标题，留空时按取值路径展示")
    private String label;
    @Schema(description = "取值路径：store 文档为字段路径如 a.b.c[0].d，cache 条目为 key/value/ttlSeconds 或 value.xxx")
    private String from;
    @Schema(description = "渲染格式：duration 时长、datetime 时间戳，留空按原值输出")
    private String type;
}
