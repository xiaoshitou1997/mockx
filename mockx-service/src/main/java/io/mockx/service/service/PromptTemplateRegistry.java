package io.mockx.service.service;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.ServiceException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import io.mockx.service.exception.PromptErrorCodeEnum;

import io.mockx.service.service.PromptVariable;

@Component
public class PromptTemplateRegistry {

    public static final String AGENT_SYSTEM = "agent-system";
    public static final String AGENT_CONTINUE_INSTRUCTION = "agent-continue-instruction";
    public static final String AGENT_CONTEXT_SUMMARY_SYSTEM = "agent-context-summary-system";
    public static final String AGENT_ENDPOINT_SCOPE = "agent-endpoint-scope";
    public static final String AGENT_SCENE_SCOPE = "agent-scene-scope";
    public static final String AGENT_PROTOCOL_PREFIX = "agent-protocol-";
    public static final String AGENT_PLAN_VALIDATION = "agent-plan-validation";
    public static final String AGENT_PLAN_MODE_BLOCKED = "agent-plan-mode-blocked";
    public static final String AGENT_MODE_PREFIX = "agent-mode-";
    public static final String AGENT_APPROVED_PLAN = "agent-approved-plan";

    private static final String PROMPT_ROOT = "prompts/";
    private static final String PROMPT_EXTENSION = ".md";

    private final ConcurrentMap<String, String> cache = new ConcurrentHashMap<>();

    public String get(String name) {
        Asserts.isTrue(isValidName(name), PromptErrorCodeEnum.PROMPT_NAME_INVALID);
        return cache.computeIfAbsent(name, this::load);
    }

    public String render(String name, PromptVariable... variables) {
        String prompt = get(name);
        for (PromptVariable variable : variables) {
            prompt = prompt.replace("{" + variable.getName() + "}", variable.getValue());
        }
        return prompt;
    }

    private boolean isValidName(String name) {
        return name != null && !name.isBlank() && !name.contains("..") && !name.startsWith("/")
                && !name.contains("\\");
    }

    private String load(String name) {
        try {
            return StreamUtils.copyToString(new ClassPathResource(PROMPT_ROOT + name + PROMPT_EXTENSION)
                    .getInputStream(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new ServiceException(PromptErrorCodeEnum.PROMPT_NOT_FOUND, name);
        }
    }
}
