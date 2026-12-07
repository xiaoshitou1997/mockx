package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.exception.PromptErrorCodeEnum;
import io.mockx.service.service.PromptTemplate;
import io.mockx.service.service.PromptVariable;

class PromptTemplateTest {

    private final PromptTemplate promptTemplate = new PromptTemplate();

    @Test
    void loadsAgentSystemPrompt() {
        assertThat(promptTemplate.get(PromptTemplate.AGENT_SYSTEM)).contains("MockX design agent");
    }

    @Test
    void rendersScopeVariables() {
        String prompt = promptTemplate.render(PromptTemplate.AGENT_ENDPOINT_SCOPE,
                new PromptVariable("SERVER_ID", "7"));

        assertThat(prompt).contains("Server 7");
    }

    @Test
    void rejectsUnsafePromptName() {
        assertThatThrownBy(() -> promptTemplate.get("../application"))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(PromptErrorCodeEnum.PROMPT_NAME_INVALID);
    }

    @Test
    void rejectsBlankPromptName() {
        assertThatThrownBy(() -> promptTemplate.get("  "))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(PromptErrorCodeEnum.PROMPT_NAME_INVALID);
    }

    @Test
    void reportsUnknownTemplateAsBusinessFailure() {
        assertThatThrownBy(() -> promptTemplate.get("no-such-prompt"))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(PromptErrorCodeEnum.PROMPT_NOT_FOUND);
    }
}
