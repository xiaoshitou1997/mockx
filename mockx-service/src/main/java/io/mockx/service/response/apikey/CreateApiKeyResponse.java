package io.mockx.service.response.apikey;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "API Key 创建结果响应载体")
@Data
@AllArgsConstructor
public class CreateApiKeyResponse {
    @Schema(description = "API Key 主键 ID")
    private Long id;
    @Schema(description = "API Key 名称，未传时使用默认名称")
    private String name;
    @Schema(description = "完整密钥明文，仅在本次响应中返回，服务端只保存哈希，请立即保存")
    private String key;
    @Schema(description = "面向用户的仅展示一次提示文案")
    private String message;
}
