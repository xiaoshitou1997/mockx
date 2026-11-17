package io.mockx;

import io.mockx.config.LlmProperties;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LlmPropertiesTest {

    @Test
    void visionCapabilityComesFromImageInput() {
        LlmProperties properties = new LlmProperties();

        properties.getModel().setInput(Arrays.asList("text", "image", "pdf"));
        assertTrue(properties.supportsVision());

        properties.getModel().setInput(Arrays.asList("text", "pdf"));

        assertFalse(properties.supportsVision());

        properties.getModel().setContext(0);
        assertEquals(1, properties.getModel().getContext());
    }
}
