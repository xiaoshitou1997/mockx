package io.mockx;

import com.unboundid.ldap.sdk.LDAPBindException;
import com.unboundid.ldap.sdk.LDAPConnection;
import com.unboundid.ldap.sdk.LDAPException;
import com.unboundid.ldap.sdk.ResultCode;
import com.unboundid.ldap.sdk.SearchResult;
import com.unboundid.ldap.sdk.SearchResultEntry;
import com.unboundid.ldap.sdk.SearchScope;
import com.unboundid.util.ssl.SSLUtil;
import com.unboundid.util.ssl.TrustAllTrustManager;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.ldap.LdapProtocolServer;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.util.TestSelfSignedCertificate;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LdapMockLoopTest {

    @Test
    void ldapClientBindsSearchesAndFailsOverBadCredentials() throws Exception {
        int port = freePort();
        LdapProtocolServer server = new LdapProtocolServer(server(port));
        List<RequestLogEvent> logs = new CopyOnWriteArrayList<>();
        server.setRequestLogSink(logs::add);
        applyScenes(server);
        server.start();

        LDAPConnection connection = new LDAPConnection();
        try {
            connection.connect("127.0.0.1", port);
            assertEquals(ResultCode.SUCCESS, connection.bind("cn=admin,dc=mockx,dc=io", "secret").getResultCode());

            List<Map<String, Object>> sessions = server.sessionsSnapshot();
            assertEquals(1, sessions.size());
            assertEquals("cn=admin,dc=mockx,dc=io", sessions.get(0).get("bind_dn"));
            assertEquals("bound", sessions.get(0).get("state"));

            SearchResult result = connection.search("dc=mockx,dc=io", SearchScope.SUB,
                    "(uid=alice)");
            assertEquals(1, result.getEntryCount());
            SearchResultEntry entry = result.getSearchEntries().get(0);
            assertEquals("uid=alice,ou=people,dc=mockx,dc=io", entry.getDN());
            assertEquals("Alice", entry.getAttributeValue("cn"));
            assertEquals("alice@mockx.io", entry.getAttributeValue("mail"));

            // 错误密码 -> invalidCredentials (49),UnboundID 对 bind 失败抛 LDAPBindException
            try {
                connection.bind("cn=admin,dc=mockx,dc=io", "wrong");
                throw new AssertionError("bind with wrong password should fail");
            } catch (LDAPBindException e) {
                assertEquals(ResultCode.INVALID_CREDENTIALS, e.getResultCode());
            }

            assertTrue(logs.stream().anyMatch(log -> log.getStatus() == RequestLogStatus.MATCHED
                    && "bind".equals(log.getRequestPayload().get("operation"))));
            assertTrue(logs.stream().anyMatch(log -> log.getStatus() == RequestLogStatus.MATCHED
                    && "search".equals(log.getRequestPayload().get("operation"))));
        } finally {
            connection.close();
            server.stop();
        }
    }

    @Test
    void ldapsClientBindsOverTls() throws Exception {
        int port = freePort();
        TestSelfSignedCertificate certificate = new TestSelfSignedCertificate("localhost");
        ServerEntity entity = server(port);
        entity.setTlsEnabled(true);
        entity.setCertPem(pem("CERTIFICATE", certificate.cert().getEncoded()));
        entity.setKeyPem(pem("PRIVATE KEY", certificate.key().getEncoded()));
        LdapProtocolServer server = new LdapProtocolServer(entity);
        applyScenes(server);
        server.start();

        SSLUtil sslUtil = new SSLUtil(null, new TrustAllTrustManager());
        try (LDAPConnection connection = new LDAPConnection(sslUtil.createSSLSocketFactory(),
                "127.0.0.1", port)) {
            assertEquals(ResultCode.SUCCESS,
                    connection.bind("cn=admin,dc=mockx,dc=io", "secret").getResultCode());
        } finally {
            server.stop();
            certificate.delete();
        }
    }

    @Test
    void ldapSearchRejectedBeforeBind() throws Exception {
        int port = freePort();
        LdapProtocolServer server = new LdapProtocolServer(server(port));
        applyScenes(server);
        server.start();

        LDAPConnection connection = new LDAPConnection();
        try {
            connection.connect("127.0.0.1", port);
            try {
                connection.search("dc=mockx,dc=io", SearchScope.SUB, "(objectClass=*)");
                throw new AssertionError("search before bind should fail");
            } catch (LDAPException e) {
                assertEquals(50, e.getResultCode().intValue());
            }
        } finally {
            connection.close();
            server.stop();
        }
    }

    private void applyScenes(LdapProtocolServer server) {
        EndpointEntity bindEndpoint = new EndpointEntity();
        bindEndpoint.setId(1L);
        bindEndpoint.setName("bind");
        bindEndpoint.setRoute(values("operation", "bind"));

        SceneEntity bindOk = new SceneEntity();
        bindOk.setId(11L);
        bindOk.setEndpointId(1L);
        bindOk.setName("ok");
        bindOk.setPriority(10);
        bindOk.setCondition(values("password", "secret"));
        bindOk.setResponsePayload(values("result_code", 0));

        SceneEntity bindFail = new SceneEntity();
        bindFail.setId(12L);
        bindFail.setEndpointId(1L);
        bindFail.setName("fail");
        bindFail.setPriority(0);
        bindFail.setCondition(new LinkedHashMap<String, Object>());
        bindFail.setResponsePayload(values("result_code", 49));

        EndpointEntity searchEndpoint = new EndpointEntity();
        searchEndpoint.setId(2L);
        searchEndpoint.setName("search");
        searchEndpoint.setRoute(values("operation", "search"));

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("dn", "uid=alice,ou=people,dc=mockx,dc=io");
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("cn", "Alice");
        attributes.put("mail", "alice@mockx.io");
        attributes.put("objectClass", Collections.singletonList("inetOrgPerson"));
        entry.put("attributes", attributes);

        SceneEntity searchScene = new SceneEntity();
        searchScene.setId(21L);
        searchScene.setEndpointId(2L);
        searchScene.setName("alice");
        searchScene.setPriority(0);
        searchScene.setCondition(values("filter", "(uid=alice)"));
        searchScene.setResponsePayload(values("result_code", 0, "entries", Collections.singletonList(entry)));

        Map<Long, List<SceneEntity>> scenes = new LinkedHashMap<>();
        scenes.put(1L, java.util.Arrays.asList(bindOk, bindFail));
        scenes.put(2L, Collections.singletonList(searchScene));
        server.apply(java.util.Arrays.asList(bindEndpoint, searchEndpoint), scenes);
    }

    private ServerEntity server(int port) {
        ServerEntity server = new ServerEntity();
        server.setId(1L);
        server.setName("ldap-loop");
        server.setHost("127.0.0.1");
        server.setPort(port);
        server.setTlsEnabled(false);
        return server;
    }

    private int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private String pem(String type, byte[] value) {
        return "-----BEGIN " + type + "-----\n"
                + java.util.Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(value)
                + "\n-----END " + type + "-----";
    }

    private Map<String, Object> values(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]);
        return result;
    }
}
