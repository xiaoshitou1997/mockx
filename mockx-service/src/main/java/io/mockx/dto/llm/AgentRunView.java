package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
public class AgentRunView {
    private Long id;
    private String status;
    private String mode;
    private Long mockPlanId;
    private Integer completedOperations;
    private String summary;
    private String errorCode;
    private String errorMessage;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<AgentRunOperationView> operations;
}
