package io.mockx.protocol.ldap;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LdapConstantsTest {

    @Test
    void resultCodeParsesNumbersNamesAndHex() {
        assertEquals(49, LdapConstants.resultCode(Integer.valueOf(49), 0));
        assertEquals(49, LdapConstants.resultCode("invalidCredentials", 0));
        assertEquals(0x0F, LdapConstants.resultCode("0x0F", 0));
        assertEquals(7, LdapConstants.resultCode("not-a-code", 7));
        assertEquals(7, LdapConstants.resultCode(null, 7));
    }

    @Test
    void operationNamesRoundTrip() {
        for (String name : Arrays.asList("bind", "search", "unbind", "compare", "abandon")) {
            assertEquals(name, LdapConstants.operationName(LdapConstants.operationTag(name)));
        }
        assertEquals(-1, LdapConstants.operationTag("nope"));
        assertEquals(-1, LdapConstants.operationTag(null));
        assertNull(LdapConstants.operationName(0x99));
    }

    @Test
    void responseTagsMapCorrectly() {
        assertEquals(LdapConstants.BIND_RESPONSE, LdapConstants.responseTag(LdapConstants.BIND_REQUEST));
        assertEquals(LdapConstants.SEARCH_RESULT_DONE, LdapConstants.responseTag(LdapConstants.SEARCH_REQUEST));
        assertEquals(LdapConstants.MODIFY_RESPONSE, LdapConstants.responseTag(LdapConstants.MODIFY_REQUEST));
        assertEquals(LdapConstants.ADD_RESPONSE, LdapConstants.responseTag(LdapConstants.ADD_REQUEST));
        assertEquals(LdapConstants.DELETE_RESPONSE, LdapConstants.responseTag(LdapConstants.DELETE_REQUEST));
        assertEquals(LdapConstants.MODIFY_DN_RESPONSE, LdapConstants.responseTag(LdapConstants.MODIFY_DN_REQUEST));
        assertEquals(LdapConstants.COMPARE_RESPONSE, LdapConstants.responseTag(LdapConstants.COMPARE_REQUEST));
        assertEquals(LdapConstants.EXTENDED_RESPONSE, LdapConstants.responseTag(0x99));
    }

    @Test
    void resultMessageCoversKnownCodes() {
        assertEquals("success", LdapConstants.resultMessage(0));
        assertEquals("invalidCredentials", LdapConstants.resultMessage(49));
        assertEquals("noSuchObject", LdapConstants.resultMessage(32));
        assertEquals("other", LdapConstants.resultMessage(999));
    }

    @Test
    void knownRequestAndResponseTags() {
        assertTrue(LdapConstants.isKnownRequest(LdapConstants.BIND_REQUEST));
        assertTrue(LdapConstants.isKnownRequest(LdapConstants.EXTENDED_REQUEST));
        assertFalse(LdapConstants.isKnownRequest(LdapConstants.BIND_RESPONSE));
        assertTrue(LdapConstants.isResponseTag(LdapConstants.BIND_RESPONSE));
        assertTrue(LdapConstants.isResponseTag(LdapConstants.INTERMEDIATE_RESPONSE));
        assertFalse(LdapConstants.isResponseTag(LdapConstants.BIND_REQUEST));
    }
}
