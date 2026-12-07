package io.mockx.service.response.script;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "查询脚本语言列表响应载体")
@Data
@AllArgsConstructor
public class ListScriptLanguagesResponse {
    @Schema(description = "脚本引擎支持的语言名称列表")
    private List<String> languages;
}
