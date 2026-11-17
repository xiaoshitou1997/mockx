package io.mockx.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ProblemServerView {
    private Long serverId;
    private String serverName;
    private long failedRequests;
    private long requests;
}
