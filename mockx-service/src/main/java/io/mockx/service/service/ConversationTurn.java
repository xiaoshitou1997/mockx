package io.mockx.service.service;

import lombok.Data;

import java.util.List;

@Data
public class ConversationTurn {

    private String role;
    private Object content;
    private List<TurnToolCall> toolCalls;
    private String toolCallId;
}
