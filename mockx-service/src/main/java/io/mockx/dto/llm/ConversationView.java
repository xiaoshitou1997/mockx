package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.enums.ConversationStatus;

@Data
@AllArgsConstructor
public class ConversationView {
    private Long id;
    private Long serverId;
    private Long endpointId;
    private String title;
    private ConversationStatus status;
}
