package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;


@Schema(description = "Server 管理页面板声明，描述一块数据的来源与展示方式")
@Data
public class PanelTemplate {
    @Schema(description = "面板标题")
    private String title;
    @Schema(description = "面板类型：table 表格、stat 指标卡、list 列表")
    private String type;
    @Schema(description = "表格列定义，留空时由数据字段自动推断")
    private List<PanelColumn> columns;
}
