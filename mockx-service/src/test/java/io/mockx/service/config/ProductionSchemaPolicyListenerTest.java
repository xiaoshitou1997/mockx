package io.mockx.service.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.assertThatCode;
import io.mockx.service.config.ProductionSchemaPolicyListener;

class ProductionSchemaPolicyListenerTest {

    private static ProductionSchemaPolicyListener guard(String ddlAuto) {
        return new ProductionSchemaPolicyListener();
    }

    @Test
    void validateIsAccepted() {
        assertThatCode(() -> guard(null).verifySchemaPolicy("validate")).doesNotThrowAnyException();
        assertThatCode(() -> guard(null).verifySchemaPolicy("  VALIDATE ")).doesNotThrowAnyException();
    }

    @Test
    void missingPropertyFailsClosed() {
        assertThatThrownBy(() -> guard(null).verifySchemaPolicy(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ddl-auto=null");
    }

    @Test
    void updateIsRejected() {
        IllegalStateException ex = catchThrowableOfType(() -> guard(null).verifySchemaPolicy("update"), IllegalStateException.class);
        assertThat(ex).isNotNull();
        assertThat(ex.getMessage().contains("ddl-auto=update")).isTrue();
    }

    @Test
    void createDropIsRejected() {
        assertThatThrownBy(() -> guard(null).verifySchemaPolicy("create-drop")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void createIsRejected() {
        assertThatThrownBy(() -> guard(null).verifySchemaPolicy("create")).isInstanceOf(IllegalStateException.class);
    }
}
