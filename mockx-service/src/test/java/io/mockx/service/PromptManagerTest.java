package io.mockx.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PromptManagerTest {
    private final PromptManager promptManager = new PromptManager();

    @Test
    void loadsAgentSystemPrompt() {
        assertTrue(promptManager.get(PromptName.AGENT_SYSTEM).contains("MockX design agent"));
    }

    @Test
    void rendersScopeVariables() {
        String prompt = promptManager.render(PromptName.AGENT_ENDPOINT_SCOPE,
                new PromptVariable("SERVER_ID", "7"));

        assertTrue(prompt.contains("Server 7"));
    }

    @Test
    void rejectsUnsafePromptName() {
        assertThrows(IllegalArgumentException.class, () -> promptManager.get("../application"));
    }
}
