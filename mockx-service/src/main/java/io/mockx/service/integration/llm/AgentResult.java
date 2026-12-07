package io.mockx.service.integration.llm;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

import io.mockx.service.response.llm.ToolCallResponse;
import io.mockx.service.response.llm.ToolResultResponse;

@Getter
public class AgentResult {
    public String reply = "";
    public boolean paused;
    public boolean cancelled;
    public final List<ToolCallResponse> toolCalls = new ArrayList<>();
    public final List<ToolResultResponse> toolResults = new ArrayList<>();

    public void setReply(String reply) {
        this.reply = reply;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }
}
