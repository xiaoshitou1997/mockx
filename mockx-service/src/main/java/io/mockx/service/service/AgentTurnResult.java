package io.mockx.service.service;

import java.util.List;

public record AgentTurnResult(String content, List<TurnToolCall> toolCalls) {
}
