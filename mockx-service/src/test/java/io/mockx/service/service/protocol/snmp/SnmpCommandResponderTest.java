package io.mockx.service.service.protocol.snmp;

import java.nio.charset.StandardCharsets;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.snmp4j.CommandResponderEvent;
import org.snmp4j.MessageDispatcher;
import org.snmp4j.PDU;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.Null;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.VariableBinding;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.snmp.SnmpCommandResponder;

@ExtendWith(MockitoExtension.class)
class SnmpCommandResponderTest {

    @Mock MessageDispatcher dispatcher;

    private final EndpointRegistry registry = new EndpointRegistry();
    private final List<RequestLogEvent> logs = new CopyOnWriteArrayList<>();
    private SnmpCommandResponder responder;

    @BeforeEach
    void setUp() {
        responder = new SnmpCommandResponder(registry, 1L, logs::add, EndpointResponseResolver.SCENE_ONLY);
    }

    private CommandResponderEvent event(PDU pdu, int mpm) {
        CommandResponderEvent e = mock(CommandResponderEvent.class);
        lenient().when(e.getPDU()).thenReturn(pdu);
        lenient().when(e.getSecurityName()).thenReturn("public".getBytes(StandardCharsets.UTF_8));
        lenient().when(e.getMessageProcessingModel()).thenReturn(mpm);
        lenient().when(e.getMessageDispatcher()).thenReturn(dispatcher);
        return e;
    }

    @Test
    void matchedGetReturnsSceneValueByRealResponder() throws Exception {
        applyEndpoint("1.3.6.1.2.1.1.1.0", "sysDescr", "GET");
        PDU pdu = new PDU();
        pdu.setType(PDU.GET);
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.1.0")));
        pdu.setRequestID(new org.snmp4j.smi.Integer32(100));

        responder.processPdu(event(pdu, SnmpConstants.version2c));

        ArgumentCaptor<PDU> captor = ArgumentCaptor.forClass(PDU.class);
        org.mockito.Mockito.verify(dispatcher).returnResponsePdu(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(byte[].class), org.mockito.ArgumentMatchers.anyInt(),
                captor.capture(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());

        PDU resp = captor.getValue();
        assertThat(resp.getType()).isEqualTo(PDU.RESPONSE);
        assertThat(resp.get(0).getVariable().toString()).isEqualTo("MockX");
        assertThat(logs).isNotNull();
        assertThat(logs.get(logs.size() - 1).getStatus()).isEqualTo(RequestLogStatusEnum.MATCHED);
        assertThat(logs.get(logs.size() - 1).getProtocol()).isEqualTo(ProtocolEnum.SNMP);
    }

    @Test
    void unmatchedEndpointLogsEndpointMiss() throws Exception {
        applyEndpoint("1.3.6.1.2.1.1.1.0", "sysDescr", "GET");
        PDU pdu = new PDU();
        pdu.setType(PDU.GET);
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.2.0")));
        pdu.setRequestID(new org.snmp4j.smi.Integer32(2));

        responder.processPdu(event(pdu, SnmpConstants.version2c));

        assertThat(logs.get(logs.size() - 1).getStatus()).isEqualTo(RequestLogStatusEnum.ENDPOINT_MISS);
    }

    @Test
    void endpointWithoutSceneReturnsSceneMiss() throws Exception {
        applyEndpointNoScene("1.3.6.1.2.1.1.1.0", "GET");
        PDU pdu = new PDU();
        pdu.setType(PDU.GET);
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.1.0")));
        pdu.setRequestID(new org.snmp4j.smi.Integer32(3));

        responder.processPdu(event(pdu, SnmpConstants.version2c));

        assertThat(logs.get(logs.size() - 1).getStatus()).isEqualTo(RequestLogStatusEnum.SCENE_MISS);
    }

    @Test
    void v1MissUsesNoSuchName() throws Exception {
        PDU pdu = new PDU();
        pdu.setType(PDU.GET);
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.9.9.9")));
        pdu.setRequestID(new org.snmp4j.smi.Integer32(4));

        responder.processPdu(event(pdu, SnmpConstants.version1));

        ArgumentCaptor<PDU> captor = ArgumentCaptor.forClass(PDU.class);
        org.mockito.Mockito.verify(dispatcher).returnResponsePdu(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(byte[].class), org.mockito.ArgumentMatchers.anyInt(),
                captor.capture(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        PDU resp = captor.getValue();
        assertThat(resp.getErrorStatus()).isEqualTo(org.snmp4j.PDU.noSuchName);
        assertThat(logs.get(logs.size() - 1).getRequestPayload().get("version")).isEqualTo("1");
    }

    @Test
    void getNextSelectsClosestHigherEndpoint() throws Exception {
        applyEndpointOid("1.3.6.1.2.1.1.1.0", "GETNEXT", "next-oid");
        PDU pdu = new PDU();
        pdu.setType(PDU.GETNEXT);
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.0.0")));
        pdu.setRequestID(new org.snmp4j.smi.Integer32(5));

        responder.processPdu(event(pdu, SnmpConstants.version2c));

        assertThat(logs.get(logs.size() - 1).getStatus()).isEqualTo(RequestLogStatusEnum.MATCHED);
    }

    @Test
    void nullPduIsIgnored() throws Exception {
        responder.processPdu(event(null, SnmpConstants.version2c));
        assertThat(logs.isEmpty()).isTrue();
    }

    @Test
    void emptyPduIsIgnored() throws Exception {
        responder.processPdu(event(new PDU(), SnmpConstants.version2c));
        assertThat(logs.isEmpty()).isTrue();
    }

    private void applyEndpoint(String oid, String name, String pduType) {
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName(name);
        scene.setCondition(emptyMap());
        scene.setResponsePayload(mapOf("type", "string", "value", "MockX", "error_status", "noError"));
        List<SceneEntity> scenes = Collections.singletonList(scene);

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName(name);
        endpoint.setRoute(mapOf("pdu_type", pduType, "oid", oid));
        registry.replace(Collections.singletonList(endpoint), Collections.singletonMap(1L, scenes));
    }

    private void applyEndpointNoScene(String oid, String pduType) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName("no-scene");
        endpoint.setRoute(mapOf("pdu_type", pduType, "oid", oid));
        registry.replace(Collections.singletonList(endpoint), Collections.emptyMap());
    }

    private void applyEndpointOid(String oid, String pduType, String value) {
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName(value);
        scene.setCondition(emptyMap());
        scene.setResponsePayload(mapOf("type", "string", "value", value, "error_status", "noError"));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName(value);
        endpoint.setRoute(mapOf("pdu_type", pduType, "oid", oid));
        registry.replace(Collections.singletonList(endpoint), Collections.singletonMap(1L, Collections.singletonList(scene)));
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kvs.length; i += 2) m.put((String) kvs[i], kvs[i + 1]);
        return m;
    }

    private static Map<String, Object> emptyMap() {
        return Collections.emptyMap();
    }
}
