package io.mockx.dto.cache;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CacheSnapshotItem {
    private String key;
    private Object value;
    private Long ttlSeconds;
}
