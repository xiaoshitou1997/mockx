package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

import io.mockx.service.response.template.TemplateDetailEndpointResponse;

@Schema(description = "查询模板详情响应载体：摘要字段加端点与场景定义")
@Data
@AllArgsConstructor
public class GetTemplateResponse {
    @Schema(description = "模板主键 ID")
    private Long id;
    @Schema(description = "模板名称")
    private String name;
    @Schema(description = "模板说明")
    private String description;
    @Schema(description = "协议名称字符串")
    private String protocol;
    @Schema(description = "模板分类")
    private String category;
    @Schema(description = "模板版本号")
    private String version;
    @Schema(description = "默认监听主机地址")
    private String host;
    @Schema(description = "默认监听端口")
    private Integer port;
    @Schema(description = "可见范围：SYSTEM/WORKSPACE/USER")
    private String scope;
    @Schema(description = "模板来源：BUILTIN 内置/SERVER 由 Server 创建/IMPORTED 导入")
    private String source;
    @Schema(description = "端点定义列表")
    private List<TemplateDetailEndpointResponse> endpoints;
}
