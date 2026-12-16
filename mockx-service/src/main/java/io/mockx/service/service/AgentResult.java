package io.mockx.service.integration.llm;

import lombok.Getter;

@Getter
public class AgentResult {
    public String reply = "";
    public boolean paused;
    public boolean cancelled;
    public int toolCallCount;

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
