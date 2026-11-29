package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.snmp.SnmpProtocolServer;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogStatus;
import org.junit.jupiter.api.Test;
import org.snmp4j.CommunityTarget;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.net.DatagramSocket;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * SNMP real end-to-end loop acceptance: starts an SNMP4J agent, issues a GET with an SNMP4J client, and verifies the configured VarBind value is returned.
 */
class SnmpMockLoopTest {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void snmpGetReturnsSceneValue() throws Exception {
        int port = freeUdpPort();
        SnmpProtocolServer server = new SnmpProtocolServer(serverEntity(1L, "test-snmp", port));
        AtomicReference<RequestLogEvent> requestLog = new AtomicReference<>();
        server.setRequestLogSink(requestLog::set);
        applySnapshot(server);
        server.start();

        DefaultUdpTransportMapping transport = new DefaultUdpTransportMapping();
        Snmp snmp = new Snmp(transport);
        transport.listen();
        try {
            CommunityTarget target = new CommunityTarget();
            target.setCommunity(new OctetString("public"));
            target.setAddress(new UdpAddress("127.0.0.1/" + port));
            target.setVersion(SnmpConstants.version2c);
            target.setRetries(1);
            target.setTimeout(2000);

            PDU pdu = new PDU();
            pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.1.0")));
            pdu.setType(PDU.GET);

            ResponseEvent event = snmp.send(pdu, target);
            assertNotNull(event.getResponse(), "should receive an SNMP response");
            String value = event.getResponse().get(0).getVariable().toString();
            assertEquals("MockX SNMP Agent", value);
            assertNotNull(requestLog.get());
            assertEquals(RequestLogStatus.MATCHED, requestLog.get().getStatus());
        } finally {
            snmp.close();
            server.stop();
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void snmpGetBulkReturnsMultipleBindings() throws Exception {
        int port = freeUdpPort();
        SnmpProtocolServer server = new SnmpProtocolServer(serverEntity(1L, "bulk-test", port));
        server.start();

        EndpointEntity ep1 = new EndpointEntity(); ep1.setId(1L); ep1.setRoute(mapOf("pdu_type", "GETBULK", "oid", "1.3.6.1.2.1.1.1.0"));
        EndpointEntity ep2 = new EndpointEntity(); ep2.setId(2L); ep2.setRoute(mapOf("pdu_type", "GETBULK", "oid", "1.3.6.1.2.1.1.5.0"));
        EndpointEntity ep3 = new EndpointEntity(); ep3.setId(3L); ep3.setRoute(mapOf("pdu_type", "GETBULK", "oid", "1.3.6.1.2.1.1.6.0"));
        SceneEntity sc1 = new SceneEntity(); sc1.setId(10L); sc1.setEndpointId(1L); sc1.setCondition(Collections.emptyMap());
        sc1.setResponsePayload(mapOf("type", "string", "value", "Agent1"));
        SceneEntity sc2 = new SceneEntity(); sc2.setId(20L); sc2.setEndpointId(2L); sc2.setCondition(Collections.emptyMap());
        sc2.setResponsePayload(mapOf("type", "string", "value", "Agent2"));
        SceneEntity sc3 = new SceneEntity(); sc3.setId(30L); sc3.setEndpointId(3L); sc3.setCondition(Collections.emptyMap());
        sc3.setResponsePayload(mapOf("type", "string", "value", "Agent3"));
        server.apply(Arrays.asList(ep1, ep2, ep3), sceneMap(
                1L, Collections.singletonList(sc1),
                2L, Collections.singletonList(sc2),
                3L, Collections.singletonList(sc3)));

        DefaultUdpTransportMapping transport = new DefaultUdpTransportMapping();
        Snmp snmp = new Snmp(transport);
        transport.listen();
        try {
            CommunityTarget target = new CommunityTarget();
            target.setCommunity(new OctetString("public"));
            target.setAddress(new UdpAddress("127.0.0.1/" + port));
            target.setVersion(SnmpConstants.version2c);
            target.setRetries(1);
            target.setTimeout(2000);

            PDU pdu = new PDU();
            pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.0")));
            pdu.setMaxRepetitions(10);
            pdu.setType(PDU.GETBULK);

            ResponseEvent event = snmp.send(pdu, target);
            assertNotNull(event.getResponse(), "should receive a GETBULK response");
            assertEquals(3, event.getResponse().size(), "should return 3 VarBindings");
        } finally {
            snmp.close();
            server.stop();
        }
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        HashMap<String, Object> m = new HashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((String) kvs[i], kvs[i + 1]);
        }
        return m;
    }

    private static Map<Long, List<SceneEntity>> sceneMap(Object... kvs) {
        HashMap<Long, List<SceneEntity>> m = new HashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((Long) kvs[i], (List<SceneEntity>) kvs[i + 1]);
        }
        return m;
    }

    private void applySnapshot(SnmpProtocolServer server) {
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("sysDescr");
        scene.setCondition(mapOf("route", mapOf("pdu_type", "GET", "oid", "1.3.6.1.2.1.1.1.0")));
        scene.setResponsePayload(mapOf("type", "string", "value", "MockX SNMP Agent", "error_status", "noError"));

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName("sysDescr");
        endpoint.setRoute(mapOf("pdu_type", "GET", "oid", "1.3.6.1.2.1.1.1.0"));

        server.apply(Collections.singletonList(endpoint),
                Collections.singletonMap(1L, Collections.singletonList(scene)));
    }

    private ServerEntity serverEntity(long id, String name, int port) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName(name);
        server.setHost("127.0.0.1");
        server.setPort(port);
        server.setTlsEnabled(false);
        return server;
    }

    private int freeUdpPort() throws Exception {
        try (DatagramSocket socket = new DatagramSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
