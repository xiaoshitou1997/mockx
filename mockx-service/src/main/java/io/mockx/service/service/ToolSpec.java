package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

@Data
@AllArgsConstructor
public class ToolSpec {

    private String name;
    private String description;
    private Map<String, Object> parameters;

    public static ToolSpec function(String name, String description, Map<String, Object> parameters) {
        return new ToolSpec(name, description, parameters);
    }
}
