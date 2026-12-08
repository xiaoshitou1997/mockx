package io.mockx.service.response.cache;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "Server 运行期缓存条目快照")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CacheSnapshotEntry {
    @Schema(description = "缓存键，含 Server 级前缀")
    private String key;
    @Schema(description = "缓存值，反序列化后的任意 JSON 结构")
    private Object value;
    @Schema(description = "剩余存活秒数，无过期时间时为 0")
    private Long ttlSeconds;
}
