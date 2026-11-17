package io.mockx.dto.llm;

import io.mockx.enums.ConversationStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class UserConversationView {
    private Long id;
    private Long serverId;
    private String serverName;
    private Long endpointId;
    private String endpointName;
    private String title;
    private ConversationStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
