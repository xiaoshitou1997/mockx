package io.mockx.config;

import io.mockx.enums.Protocol;
import io.mockx.exception.MockxErrorCodeEnum;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.databind.exc.InvalidFormatException;

import static org.assertj.core.api.Assertions.assertThat;

class ProtocolErrorResolverTest {

    private final ProtocolErrorResolver resolver = new ProtocolErrorResolver();

    @Test
    void jackson3ProtocolBindingFailureMapsToProtocolNotSupported() {
        InvalidFormatException cause = InvalidFormatException.from(null, "MQTT", "MQTT", Protocol.class);

        assertThat(resolver.resolve(new HttpMessageNotReadableException("JSON parse error", cause, null)))
                .isEqualTo(MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED);
    }

    @Test
    void otherTargetTypesAreNotClaimed() {
        InvalidFormatException cause = InvalidFormatException.from(null, "x", "x", Integer.class);

        assertThat(resolver.resolve(new HttpMessageNotReadableException("JSON parse error", cause, null))).isNull();
    }

    @Test
    void unrelatedCausesAreNotClaimed() {
        assertThat(resolver.resolve(new HttpMessageNotReadableException("broken",
                new IllegalStateException("boom"), null))).isNull();
    }
}
