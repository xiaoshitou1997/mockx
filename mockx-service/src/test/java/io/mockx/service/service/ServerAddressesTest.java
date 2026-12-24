package io.mockx.service.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ServerAddressesTest {

    @Test
    void baseConfiguredOverridesUnroutableBind() {
        assertEquals("mockx.cn", ServerAddresses.displayHost("0.0.0.0", "https://mockx.cn"));
        assertEquals("10.7.30.48", ServerAddresses.displayHost("0.0.0.0", "http://10.7.30.48"));
        assertEquals("mockx.cn", ServerAddresses.displayHost("127.0.0.1", "https://mockx.cn"));
    }

    @Test
    void baseEmptyFallsBackToLegacy() {
        assertEquals("127.0.0.1", ServerAddresses.displayHost("0.0.0.0", ""));
        assertEquals("127.0.0.1", ServerAddresses.displayHost("0.0.0.0", null));
        assertEquals("192.168.1.5", ServerAddresses.displayHost("192.168.1.5", ""));
    }

    @Test
    void hostOfParses() {
        assertEquals("mockx.cn", ServerAddresses.hostOf("https://mockx.cn"));
        assertEquals("mockx.cn", ServerAddresses.hostOf("https://mockx.cn/"));
        assertEquals("10.7.30.48", ServerAddresses.hostOf("http://10.7.30.48:8080/base"));
        assertEquals("::1", ServerAddresses.hostOf("http://[::1]:8080"));
        assertEquals("plain.host", ServerAddresses.hostOf("plain.host"));
        assertNull(ServerAddresses.hostOf("  "));
        assertNull(ServerAddresses.hostOf(null));
    }
}
