package io.mockx.protocol.fault;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FaultInjectionTest {

    @Test
    void nullDelayReturnsZero() {
        assertEquals(0L, FaultInjection.resolveDelay(null));
    }

    @Test
    void numberDelay() {
        assertEquals(150L, FaultInjection.resolveDelay(150));
        assertEquals(150L, FaultInjection.resolveDelay(150L));
        assertEquals(150L, FaultInjection.resolveDelay(new BigDecimal("150")));
        assertEquals(0L, FaultInjection.resolveDelay(-50));
        assertEquals(0L, FaultInjection.resolveDelay(new BigDecimal("-5")));
    }

    @Test
    void mapWithoutTypeIsFixed() {
        assertEquals(200L, FaultInjection.resolveDelay(mapOf("ms", 200)));
    }

    @Test
    void mapExplicitFixedType() {
        assertEquals(200L, FaultInjection.resolveDelay(mapOf("type", "fixed", "ms", 200)));
    }

    @Test
    void uniformDelayWithinBounds() {
        for (int i = 0; i < 50; i++) {
            long d = FaultInjection.resolveDelay(mapOf("type", "uniform", "lower", 10, "upper", 20));
            assertTrue(d >= 10 && d <= 20, "out of bounds: " + d);
        }
    }

    @Test
    void uniformReversedBoundsReturnsLower() {
        assertEquals(5L, FaultInjection.resolveDelay(mapOf("type", "uniform", "lower", 5, "upper", 2)));
    }

    @Test
    void uniformMissingDefaults() {
        for (int i = 0; i < 50; i++) {
            long d = FaultInjection.resolveDelay(mapOf("type", "uniform"));
            assertTrue(d >= 0, "neg: " + d);
        }
    }

    @Test
    void lognormalNonNegative() {
        for (int i = 0; i < 100; i++) {
            long d = FaultInjection.resolveDelay(mapOf("type", "lognormal", "median", 100, "sigma", 0.5));
            assertTrue(d >= 0, "neg: " + d);
        }
    }

    @Test
    void lognormalDefaults() {
        for (int i = 0; i < 50; i++) {
            assertTrue(FaultInjection.resolveDelay(mapOf("type", "lognormal")) >= 0);
        }
    }

    @Test
    void unknownTypeReturnsZero() {
        assertEquals(0L, FaultInjection.resolveDelay(mapOf("type", "weird", "ms", 100)));
    }

    @Test
    void consumeDelayRemovesAndReturns() {
        Map<String, Object> payload = mapOf("delay", 300, "body", "x");
        assertEquals(300L, FaultInjection.consumeDelay(payload));
        assertFalse(payload.containsKey("delay"));
        assertTrue(payload.containsKey("body"));
    }

    @Test
    void consumeDelayFixedDelayMillisecondsFallback() {
        Map<String, Object> payload = mapOf("fixedDelayMilliseconds", 120, "keep", 1);
        assertEquals(120L, FaultInjection.consumeDelay(payload));
        assertFalse(payload.containsKey("fixedDelayMilliseconds"));
    }

    @Test
    void consumeDelayNullPayload() {
        assertEquals(0L, FaultInjection.consumeDelay(null));
    }

    @Test
    void consumeDelayNoDelay() {
        Map<String, Object> payload = mapOf("body", "x");
        assertEquals(0L, FaultInjection.consumeDelay(payload));
        assertTrue(payload.containsKey("body"));
    }

    @Test
    void consumeFaultReturnsAndRemoves() {
        Map<String, Object> payload = mapOf("fault", "EMPTY_RESPONSE");
        assertEquals("EMPTY_RESPONSE", FaultInjection.consumeFault(payload));
        assertFalse(payload.containsKey("fault"));
    }

    @Test
    void consumeFaultNullPayloadOrNull() {
        assertNull(FaultInjection.consumeFault(null));
        assertEquals(null, FaultInjection.consumeFault(mapOf("body", "x")));
        Map<String, Object> payload = mapOf("fault", null);
        assertNull(FaultInjection.consumeFault(payload));
        assertFalse(payload.containsKey("fault"));
    }

    @Test
    void faultConstants() {
        assertEquals("EMPTY_RESPONSE", FaultInjection.FAULT_EMPTY_RESPONSE);
        assertEquals("MALFORMED_RESPONSE_CHUNK", FaultInjection.FAULT_MALFORMED_RESPONSE_CHUNK);
        assertEquals("RANDOM_DATA_THEN_CLOSE", FaultInjection.FAULT_RANDOM_DATA_THEN_CLOSE);
        assertEquals("CONNECTION_RESET_BY_PEER", FaultInjection.FAULT_CONNECTION_RESET_BY_PEER);
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((String) kvs[i], kvs[i + 1]);
        }
        return m;
    }
}