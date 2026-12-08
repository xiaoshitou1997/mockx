package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.exception.PromptErrorCodeEnum;
import io.mockx.service.service.PromptTemplateRegistry;
import io.mockx.service.service.PromptVariable;

class PromptTemplateRegistryTest {

    private final PromptTemplateRegistry promptTemplateRegistry = new PromptTemplateRegistry();

    @Test
    void loadsAgentSystemPrompt() {
        assertThat(promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_SYSTEM)).contains("MockX design agent");
    }

    @Test
    void rendersScopeVariables() {
        String prompt = promptTemplateRegistry.render(PromptTemplateRegistry.AGENT_ENDPOINT_SCOPE,
                new PromptVariable("SERVER_ID", "7"));

        assertThat(prompt).contains("Server 7");
    }

    @Test
    void rejectsUnsafePromptName() {
        assertThatThrownBy(() -> promptTemplateRegistry.get("../application"))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(PromptErrorCodeEnum.PROMPT_NAME_INVALID);
    }

    @Test
    void rejectsBlankPromptName() {
        assertThatThrownBy(() -> promptTemplateRegistry.get("  "))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(PromptErrorCodeEnum.PROMPT_NAME_INVALID);
    }

    @Test
    void reportsUnknownTemplateAsBusinessFailure() {
        assertThatThrownBy(() -> promptTemplateRegistry.get("no-such-prompt"))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(PromptErrorCodeEnum.PROMPT_NOT_FOUND);
    }
}
