package io.mockx.service.service.protocol.ldap;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.ldap.LdapProtocol;

class LdapProtocolTest {

    @Test
    void resultCodeParsesNumbersNamesAndHex() {
        assertThat(LdapProtocol.resultCode(Integer.valueOf(49), 0)).isEqualTo(49);
        assertThat(LdapProtocol.resultCode("invalidCredentials", 0)).isEqualTo(49);
        assertThat(LdapProtocol.resultCode("0x0F", 0)).isEqualTo(0x0F);
        assertThat(LdapProtocol.resultCode(null, 7)).isEqualTo(7);
    }

    @Test
    void resultCodeRejectsUnknownName() {
        assertThatThrownBy(() -> LdapProtocol.resultCode("not-a-code", 7))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("LDAP result code could not be parsed");
    }

    @Test
    void operationNamesRoundTrip() {
        for (String name : Arrays.asList("bind", "search", "unbind", "compare", "abandon")) {
            assertThat(LdapProtocol.operationName(LdapProtocol.operationTag(name))).isEqualTo(name);
        }
        assertThat(LdapProtocol.operationTag("nope")).isEqualTo(-1);
        assertThat(LdapProtocol.operationTag(null)).isEqualTo(-1);
        assertThat(LdapProtocol.operationName(0x99)).isNull();
    }

    @Test
    void responseTagsMapCorrectly() {
        assertThat(LdapProtocol.responseTag(LdapProtocol.BIND_REQUEST)).isEqualTo(LdapProtocol.BIND_RESPONSE);
        assertThat(LdapProtocol.responseTag(LdapProtocol.SEARCH_REQUEST)).isEqualTo(LdapProtocol.SEARCH_RESULT_DONE);
        assertThat(LdapProtocol.responseTag(LdapProtocol.MODIFY_REQUEST)).isEqualTo(LdapProtocol.MODIFY_RESPONSE);
        assertThat(LdapProtocol.responseTag(LdapProtocol.ADD_REQUEST)).isEqualTo(LdapProtocol.ADD_RESPONSE);
        assertThat(LdapProtocol.responseTag(LdapProtocol.DELETE_REQUEST)).isEqualTo(LdapProtocol.DELETE_RESPONSE);
        assertThat(LdapProtocol.responseTag(LdapProtocol.MODIFY_DN_REQUEST)).isEqualTo(LdapProtocol.MODIFY_DN_RESPONSE);
        assertThat(LdapProtocol.responseTag(LdapProtocol.COMPARE_REQUEST)).isEqualTo(LdapProtocol.COMPARE_RESPONSE);
        assertThat(LdapProtocol.responseTag(0x99)).isEqualTo(LdapProtocol.EXTENDED_RESPONSE);
    }

    @Test
    void resultMessageCoversKnownCodes() {
        assertThat(LdapProtocol.resultMessage(0)).isEqualTo("success");
        assertThat(LdapProtocol.resultMessage(49)).isEqualTo("invalidCredentials");
        assertThat(LdapProtocol.resultMessage(32)).isEqualTo("noSuchObject");
        assertThat(LdapProtocol.resultMessage(999)).isEqualTo("other");
    }

    @Test
    void knownRequestAndResponseTags() {
        assertThat(LdapProtocol.isKnownRequest(LdapProtocol.BIND_REQUEST)).isTrue();
        assertThat(LdapProtocol.isKnownRequest(LdapProtocol.EXTENDED_REQUEST)).isTrue();
        assertThat(LdapProtocol.isKnownRequest(LdapProtocol.BIND_RESPONSE)).isFalse();
        assertThat(LdapProtocol.isResponseTag(LdapProtocol.BIND_RESPONSE)).isTrue();
        assertThat(LdapProtocol.isResponseTag(LdapProtocol.INTERMEDIATE_RESPONSE)).isTrue();
        assertThat(LdapProtocol.isResponseTag(LdapProtocol.BIND_REQUEST)).isFalse();
    }
}
