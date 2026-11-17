package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AgentRunOperationView {
    private Long id;
    private Integer sequence;
    private String tool;
    private String toolCallId;
    private String arguments;
    private String status;
    private String result;
    private java.time.LocalDateTime startedAt;
    private java.time.LocalDateTime completedAt;
    private String errorCode;
    private String errorMessage;
}
