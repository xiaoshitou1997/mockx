package io.mockx.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class PromptManager {
    private static final String PROMPT_ROOT = "prompts/";
    private static final String PROMPT_EXTENSION = ".md";

    private final ConcurrentMap<String, String> cache = new ConcurrentHashMap<>();

    public String get(String name) {
        if (name.contains("..") || name.startsWith("/")) {
            throw new IllegalArgumentException("Invalid prompt name");
        }
        return cache.computeIfAbsent(name, this::load);
    }

    public String render(String name, PromptVariable... variables) {
        String prompt = get(name);
        for (PromptVariable variable : variables) {
            prompt = prompt.replace("{" + variable.getName() + "}", variable.getValue());
        }
        return prompt;
    }

    private String load(String name) {
        try {
            return StreamUtils.copyToString(new ClassPathResource(PROMPT_ROOT + name + PROMPT_EXTENSION)
                    .getInputStream(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to load prompt: " + name, e);
        }
    }
}
