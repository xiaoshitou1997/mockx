package io.mockx.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
public class DashboardView {

    private long users;
    private long servers;
    private long runningServers;
    private long endpoints;
    private long scenes;
    private long requests;
    private long matchedRequests;
    private long failedRequests;
    private LocalDateTime lastRequestAt;
    private ProtocolOverviewView protocolOverview;
    private int rangeHours;
    private List<RequestTrendView> requestTrend;
    private List<RequestStatusBreakdownView> statusBreakdown;
    private List<ProtocolBreakdownView> protocolBreakdown;
    private List<ProblemServerView> problemServers;
    private List<RecentRequestView> recentRequests;
}
