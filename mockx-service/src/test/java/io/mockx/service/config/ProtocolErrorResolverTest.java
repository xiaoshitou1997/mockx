package io.mockx.service.config;

import io.mockx.service.entity.enums.ProtocolEnum;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.databind.exc.InvalidFormatException;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.config.ProtocolErrorResolver;

class ProtocolErrorResolverTest {

    private final ProtocolErrorResolver resolver = new ProtocolErrorResolver();

    @Test
    void jackson3ProtocolBindingFailureMapsToProtocolNotSupported() {
        InvalidFormatException cause = InvalidFormatException.from(null, "MQTT", "MQTT", ProtocolEnum.class);

        assertThat(resolver.resolve(new HttpMessageNotReadableException("JSON parse error", cause, null)))
                .isEqualTo(ServerErrorCodeEnum.PROTOCOL_NOT_SUPPORTED);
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
