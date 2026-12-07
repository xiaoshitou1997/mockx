package io.mockx.service.config;

import lombok.Data;

import java.util.List;


@Data
public class LlmModel {
    private String id;
    private List<String> input;

    private int context;
}
