package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

import io.mockx.service.response.llm.MockPlanScene;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Mock 方案中的单个接口定义")
public class MockPlanEndpoint {
    @Schema(description = "接口名称")
    private String name;
    @Schema(description = "HTTP 方法，保留英文，如 GET/POST/PUT/DELETE")
    private String method;
    @Schema(description = "接口路径，如 /api/orders/{id}")
    private String path;
    @Schema(description = "请求体 JSON Schema 定义，键值结构由模型给出")
    private Map<String, Object> requestSchema;
    @Schema(description = "响应体 JSON Schema 定义，键值结构由模型给出")
    private Map<String, Object> responseSchema;
    @Schema(description = "该接口下的场景定义列表")
    private List<MockPlanScene> scenes;
    @Schema(description = "路由匹配条件，按服务协议的路由字段组织")
    private Map<String, Object> route;
}
