package io.mockx.config;

import lombok.Data;

import java.util.List;

@Data
public class LlmModel {
    private String id;
    private List<String> input;
    private int context = 8192;

    public void setContext(int context) {
        this.context = Math.max(1, context);
    }
}
