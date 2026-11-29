package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.snmp.SnmpProtocolServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.snmp4j.PDU;
import org.snmp4j.PDUv1;
import org.snmp4j.Snmp;
import org.snmp4j.TransportMapping;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.IpAddress;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.TimeTicks;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.net.ServerSocket;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PROTO-03: wire-level loop for SNMP Trap sink (v1/v2c logged only, no reply) and Inform reply (RFC 3416 echo). */
class SnmpTrapInformLoopTest {

    private static final String TRAP_OID_MATCHED = "1.3.6.1.6.3.1.1.5.4";
    private static final String INFORM_OID = "1.3.6.1.6.3.1.1.5.3";

    private SnmpProtocolServer server;
    private Snmp manager;
    private List<RequestLogEvent> records;
    private int port;

    @BeforeEach
    void setUp() throws Exception {
        port = freePort();
        server = new SnmpProtocolServer(serverEntity(1, "snmp-trap-loop", port));
        records = new CopyOnWriteArrayList<>();
        server.setRequestLogSink(records::add);

        EndpointEntity informEndpoint = new EndpointEntity();
        informEndpoint.setId(1L);
        informEndpoint.setName("cold-start-inform");
        informEndpoint.setRoute(mapOf("pdu_type", "INFORM", "oid", INFORM_OID));

        EndpointEntity trapEndpoint = new EndpointEntity();
        trapEndpoint.setId(2L);
        trapEndpoint.setName("link-down-trap");
        trapEndpoint.setRoute(mapOf("pdu_type", "TRAP", "oid", TRAP_OID_MATCHED));

        SceneEntity informScene = new SceneEntity();
        informScene.setId(1L);
        informScene.setEndpointId(1L);
        informScene.setName("default");
        informScene.setResponsePayload(mapOf("type", "integer", "value", 0));

        server.apply(
                java.util.Arrays.asList(informEndpoint, trapEndpoint),
                Collections.singletonMap(1L, Collections.singletonList(informScene)));
        server.start();

        manager = new Snmp(new DefaultUdpTransportMapping(new UdpAddress("127.0.0.1/0")));
        manager.listen();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (manager != null) manager.close();
        if (server != null) server.stop();
    }

    @Test
    void informAnsweredWithResponseEchoingVarbinds() throws Exception {
        PDU inform = new PDU();
        inform.setType(PDU.INFORM);
        inform.add(new VariableBinding(SnmpConstants.sysUpTime, new TimeTicks(1000)));
        inform.add(new VariableBinding(SnmpConstants.snmpTrapOID, new OID(INFORM_OID)));
        inform.add(new VariableBinding(new OID("1.3.6.1.4.1.99.1"), new OctetString("payload-x")));
        ResponseEvent event = manager.send(inform, target());
        assertNotNull(event.getResponse(), "missing Inform response (RFC 3416 requires a RESPONSE)");
        PDU response = event.getResponse();
        assertEquals(PDU.RESPONSE, response.getType());
        assertEquals(inform.getRequestID(), response.getRequestID());
        // Echo semantics: the response varbinds must cover all request OIDs (matched values are provided by the scene)
        assertEquals(inform.size(), response.size(), "Inform response should echo all varbinds");
    }

    @Test
    void v2cTrapRecordedWithoutReply() throws Exception {
        PDU trap = new PDU();
        trap.setType(PDU.TRAP);
        trap.add(new VariableBinding(SnmpConstants.sysUpTime, new TimeTicks(42)));
        trap.add(new VariableBinding(SnmpConstants.snmpTrapOID, new OID(TRAP_OID_MATCHED)));
        manager.send(trap, target());
        RequestLogEvent recorded = awaitRecord("TRAP");
        assertNotNull(recorded, "v2c Trap should be recorded in the request log");
        assertEquals(RequestLogStatusMatcher.MATCHED, recorded.getStatus());
        assertEquals(TRAP_OID_MATCHED, recorded.getRequestPayload().get("oid"), "primary OID should come from snmpTrapOID, not the first varbind (sysUpTime)");
        assertNotNull(recorded.getRequestPayload().get("varbinds"));
    }

    @Test
    void v1TrapRecordedWithEnterpriseOid() throws Exception {
        PDUv1 v1Trap = new PDUv1();
        v1Trap.setType(PDU.V1TRAP);
        v1Trap.setEnterprise(new OID("1.3.6.1.4.1.8072.999"));
        v1Trap.setGenericTrap(PDUv1.ENTERPRISE_SPECIFIC);
        v1Trap.setSpecificTrap(7);
        v1Trap.setAgentAddress(new IpAddress("127.0.0.1"));
        v1Trap.add(new VariableBinding(new OID("1.3.6.1.4.1.8072.999.1"), new OctetString("v1")));
        // A v1 Trap must be sent with the v1 message version (a v2c target would not match the V1TRAP PDU)
        manager.send(v1Trap, target(SnmpConstants.version1));
        RequestLogEvent recorded = awaitRecord("TRAP");
        assertNotNull(recorded, "v1 Trap should be recorded in the request log");
        assertEquals("1.3.6.1.4.1.8072.999", recorded.getRequestPayload().get("oid"));
        assertEquals(7, recorded.getRequestPayload().get("specific_trap"));
    }

    @Test
    void unmatchedTrapRecordedAsEndpointMiss() throws Exception {
        PDU trap = new PDU();
        trap.setType(PDU.TRAP);
        trap.add(new VariableBinding(SnmpConstants.sysUpTime, new TimeTicks(1)));
        trap.add(new VariableBinding(SnmpConstants.snmpTrapOID, new OID("1.3.6.1.6.3.1.1.5.99")));
        manager.send(trap, target());
        RequestLogEvent recorded = awaitRecord("TRAP");
        assertNotNull(recorded, "unmatched Trap should also be logged (troubleshooting visibility)");
        assertEquals(RequestLogStatusMatcher.ENDPOINT_MISS, recorded.getStatus());
    }

    // ---------- helpers ----------

    private org.snmp4j.CommunityTarget target() {
        return target(SnmpConstants.version2c);
    }

    private org.snmp4j.CommunityTarget target(int version) {
        org.snmp4j.CommunityTarget target = new org.snmp4j.CommunityTarget();
        target.setCommunity(new OctetString("public"));
        target.setAddress(new UdpAddress("127.0.0.1/" + port));
        target.setRetries(1);
        target.setTimeout(1500);
        target.setVersion(version);
        return target;
    }

    private RequestLogEvent awaitRecord(String pduType) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            for (RequestLogEvent event : records) {
                if (pduType.equals(event.getRequestPayload().get("pdu_type"))) {
                    return event;
                }
            }
            Thread.sleep(50);
        }
        return null;
    }

    /** Alias that avoids importing the enum directly into assertions, which could be confused with the status constants. */
    private static final class RequestLogStatusMatcher {
        static final Object MATCHED = io.mockx.protocol.log.RequestLogStatus.MATCHED;
        static final Object ENDPOINT_MISS = io.mockx.protocol.log.RequestLogStatus.ENDPOINT_MISS;
    }

    private static ServerEntity serverEntity(long id, String name, int port) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName(name);
        server.setHost("127.0.0.1");
        server.setPort(port);
        server.setTlsEnabled(false);
        return server;
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static Map<String, Object> mapOf(Object... pairs) {
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return map;
    }
}
