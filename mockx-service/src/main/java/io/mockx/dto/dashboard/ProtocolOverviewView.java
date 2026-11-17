package io.mockx.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

@Data
@AllArgsConstructor
public class ProtocolOverviewView {
    private String protocol;
    private int endpointCount;
    private int runningClientCount;
    private int subscriptionCount;
    private Map<String, Long> routeGroups;
}
