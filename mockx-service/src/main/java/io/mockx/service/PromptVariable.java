package io.mockx.service;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class PromptVariable {
    private final String name;
    private final String value;
}
