package io.mockx.dto.server;

import io.mockx.dto.cache.CacheSnapshotItem;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
public class ManagementOverviewView {
    private ServerSummaryView server;
    private List<CacheSnapshotItem> cache;
    private Map<String, List<Map<String, Object>>> store;
    private List<Map<String, Object>> panels;
    private List<?> recentRequests;
    private List<Map<String, Object>> sessions;
}
