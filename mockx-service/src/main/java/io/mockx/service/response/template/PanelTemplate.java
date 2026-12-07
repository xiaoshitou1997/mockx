package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import io.mockx.service.response.template.PanelColumn;


@Schema(description = "Server 管理页面板声明，描述一块数据的来源与展示方式")
@Data
public class PanelTemplate {
    @Schema(description = "面板标题")
    private String title;
    @Schema(description = "面板类型：table 表格、stat 指标卡、list 列表")
    private String type;
    @Schema(description = "兼容旧声明的缓存键前缀，命中该前缀的缓存条目作为数据源")
    private String cachePrefix;
    @Schema(description = "表格列定义，留空时由数据字段自动推断")
    private List<PanelColumn> columns;
}
