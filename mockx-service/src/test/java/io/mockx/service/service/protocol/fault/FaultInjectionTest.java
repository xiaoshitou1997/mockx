package io.mockx.service.service.protocol.fault;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.fault.FaultInjection;

class FaultInjectionTest {

    @Test
    void nullDelayReturnsZero() {
        assertThat(FaultInjection.resolveDelay(null)).isEqualTo(0L);
    }

    @Test
    void numberDelay() {
        assertThat(FaultInjection.resolveDelay(150)).isEqualTo(150L);
        assertThat(FaultInjection.resolveDelay(150L)).isEqualTo(150L);
        assertThat(FaultInjection.resolveDelay(new BigDecimal("150"))).isEqualTo(150L);
        assertThat(FaultInjection.resolveDelay(-50)).isEqualTo(0L);
        assertThat(FaultInjection.resolveDelay(new BigDecimal("-5"))).isEqualTo(0L);
    }

    @Test
    void mapWithoutTypeIsFixed() {
        assertThat(FaultInjection.resolveDelay(mapOf("ms", 200))).isEqualTo(200L);
    }

    @Test
    void mapExplicitFixedType() {
        assertThat(FaultInjection.resolveDelay(mapOf("type", "fixed", "ms", 200))).isEqualTo(200L);
    }

    @Test
    void uniformDelayWithinBounds() {
        for (int i = 0; i < 50; i++) {
            long d = FaultInjection.resolveDelay(mapOf("type", "uniform", "lower", 10, "upper", 20));
            assertThat(d >= 10 && d <= 20).as("out of bounds: " + d).isTrue();
        }
    }

    @Test
    void uniformReversedBoundsReturnsLower() {
        assertThat(FaultInjection.resolveDelay(mapOf("type", "uniform", "lower", 5, "upper", 2))).isEqualTo(5L);
    }

    @Test
    void uniformMissingDefaults() {
        for (int i = 0; i < 50; i++) {
            long d = FaultInjection.resolveDelay(mapOf("type", "uniform"));
            assertThat(d >= 0).as("neg: " + d).isTrue();
        }
    }

    @Test
    void lognormalNonNegative() {
        for (int i = 0; i < 100; i++) {
            long d = FaultInjection.resolveDelay(mapOf("type", "lognormal", "median", 100, "sigma", 0.5));
            assertThat(d >= 0).as("neg: " + d).isTrue();
        }
    }

    @Test
    void lognormalDefaults() {
        for (int i = 0; i < 50; i++) {
            assertThat(FaultInjection.resolveDelay(mapOf("type", "lognormal")) >= 0).isTrue();
        }
    }

    @Test
    void unknownTypeReturnsZero() {
        assertThat(FaultInjection.resolveDelay(mapOf("type", "weird", "ms", 100))).isEqualTo(0L);
    }

    @Test
    void consumeDelayRemovesAndReturns() {
        Map<String, Object> payload = mapOf("delay", 300, "body", "x");
        assertThat(FaultInjection.consumeDelay(payload)).isEqualTo(300L);
        assertThat(payload.containsKey("delay")).isFalse();
        assertThat(payload.containsKey("body")).isTrue();
    }

    @Test
    void consumeDelayFixedDelayMillisecondsFallback() {
        Map<String, Object> payload = mapOf("fixedDelayMilliseconds", 120, "keep", 1);
        assertThat(FaultInjection.consumeDelay(payload)).isEqualTo(120L);
        assertThat(payload.containsKey("fixedDelayMilliseconds")).isFalse();
    }

    @Test
    void consumeDelayNullPayload() {
        assertThat(FaultInjection.consumeDelay(null)).isEqualTo(0L);
    }

    @Test
    void consumeDelayNoDelay() {
        Map<String, Object> payload = mapOf("body", "x");
        assertThat(FaultInjection.consumeDelay(payload)).isEqualTo(0L);
        assertThat(payload.containsKey("body")).isTrue();
    }

    @Test
    void consumeFaultReturnsAndRemoves() {
        Map<String, Object> payload = mapOf("fault", "EMPTY_RESPONSE");
        assertThat(FaultInjection.consumeFault(payload)).isEqualTo("EMPTY_RESPONSE");
        assertThat(payload.containsKey("fault")).isFalse();
    }

    @Test
    void consumeFaultNullPayloadOrNull() {
        assertThat(FaultInjection.consumeFault(null)).isNull();
        assertThat(FaultInjection.consumeFault(mapOf("body", "x"))).isNull();
        Map<String, Object> payload = mapOf("fault", null);
        assertThat(FaultInjection.consumeFault(payload)).isNull();
        assertThat(payload.containsKey("fault")).isFalse();
    }

    @Test
    void faultConstants() {
        assertThat(FaultInjection.FAULT_EMPTY_RESPONSE).isEqualTo("EMPTY_RESPONSE");
        assertThat(FaultInjection.FAULT_MALFORMED_RESPONSE_CHUNK).isEqualTo("MALFORMED_RESPONSE_CHUNK");
        assertThat(FaultInjection.FAULT_RANDOM_DATA_THEN_CLOSE).isEqualTo("RANDOM_DATA_THEN_CLOSE");
        assertThat(FaultInjection.FAULT_CONNECTION_RESET_BY_PEER).isEqualTo("CONNECTION_RESET_BY_PEER");
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((String) kvs[i], kvs[i + 1]);
        }
        return m;
    }
}
