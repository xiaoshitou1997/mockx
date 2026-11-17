package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class MessageView {
    private Long id;
    private Long agentRunId;
    private String role;
    private String content;
    private List<MessageAttachmentView> attachments;
}
