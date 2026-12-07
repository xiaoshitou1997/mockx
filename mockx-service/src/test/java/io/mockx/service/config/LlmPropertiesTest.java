package io.mockx.service.config;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.config.LlmModel;
import io.mockx.service.config.LlmProperties;

class LlmPropertiesTest {

    private LlmProperties properties(LlmModel model) {
        LlmProperties properties = new LlmProperties();
        properties.setModel(model);
        return properties;
    }

    private LlmModel model(List<String> input) {
        LlmModel model = new LlmModel();
        model.setId("agnes-3.0-flash");
        model.setInput(input);
        model.setContext(128000);
        return model;
    }

    @Test
    void visionIsSupportedWhenImageIsDeclared() {
        LlmProperties properties = properties(model(Arrays.asList("text", "image")));

        assertThat(properties.supportsVision()).isTrue();
        assertThat(properties.supportsInput("image")).isTrue();
    }

    @Test
    void visionIsUnsupportedWhenImageIsNotDeclared() {
        LlmProperties properties = properties(model(Arrays.asList("text", "pdf")));

        assertThat(properties.supportsVision()).isFalse();
        assertThat(properties.supportsInput("image")).isFalse();
    }

    @Test
    void visionIsUnsupportedWhenNoModelIsConfigured() {
        assertThat(properties(null).supportsVision()).isFalse();
    }

    @Test
    void visionIsUnsupportedWhenTheInputListIsUnset() {
        assertThat(properties(model(null)).supportsVision()).isFalse();
    }
}
