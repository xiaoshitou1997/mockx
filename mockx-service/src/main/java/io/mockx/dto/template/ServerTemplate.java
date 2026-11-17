package io.mockx.dto.template;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 模板的 JSON 可序列化形态：用于内置 seed 文件加载、导入导出、AI 生成。
 * 与实体解耦，实例化时由 TemplateService 落库。
 */
@Data
public class ServerTemplate {

    private String name;
    private String description;
    private String protocol;
    private String category;
    private String version;
    private String host;
    private Integer port;
    private List<EndpointTemplate> endpoints = new ArrayList<>();
    private List<PanelTemplate> panels = new ArrayList<>();
}
