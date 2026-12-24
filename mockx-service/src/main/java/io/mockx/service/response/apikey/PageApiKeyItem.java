package io.mockx.service.response.apikey;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;


@Schema(description = "API Key 列表行视图载体")
@Data
@AllArgsConstructor
public class PageApiKeyItem {
    @Schema(description = "API Key 主键 ID")
    private Long id;
    @Schema(description = "API Key 名称")
    private String name;
    @Schema(description = "密钥前缀，用于识别密钥，不返回完整明文")
    private String keyPrefix;
    @Schema(description = "是否有效，吊销后为 false")
    private Boolean active;
    @Schema(description = "创建时间")
    private Instant createdAt;
    @Schema(description = "最近一次鉴权使用时间，null=从未使用")
    private Instant lastUsedAt;
}
