package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class LlmCapabilitiesView {
    private String modelId;
    private List<String> input;
    private int context;
    private boolean visionSupported;
}
