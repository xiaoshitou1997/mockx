package io.mockx.service.service.protocol.smpp;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.smpp.SmppChannelHandler;
import io.mockx.service.service.protocol.smpp.SmppMessageCodec;
import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocol;
import io.mockx.service.service.protocol.smpp.SmppSessionManager;

class SmppChannelHandlerTest {

    @Test
    void bindAndSubmitReturnSceneResponseAndDelivery() {
        EndpointRegistry registry = registry("submit_sm", responseWithDelivery());
        List<RequestLogEvent> logs = new ArrayList<>();
        SmppSessionManager sessions = new SmppSessionManager();
        EmbeddedChannel channel = new EmbeddedChannel(new SmppChannelHandler(registry, 1L, logs::add,
                EndpointResponseResolver.SCENE_ONLY, sessions));

        assertThat(channel.writeInbound(SmppTestPdus.bind(1))).isFalse();
        SmppPdu bindResponse = channel.readOutbound();
        assertThat(bindResponse.getCommandId()).isEqualTo(SmppProtocol.responseId(SmppProtocol.BIND_TRANSCEIVER));
        assertThat(sessions.boundCount()).isEqualTo(1);

        assertThat(channel.writeInbound(SmppTestPdus.submit(2, "1000", "13800138000", "hello"))).isFalse();
        SmppPdu submitResponse = channel.readOutbound();
        assertThat(submitResponse.getCommandId()).isEqualTo(SmppProtocol.responseId(SmppProtocol.SUBMIT_SM));
        assertThat(SmppMessageCodec.decode(submitResponse).get("message_id")).isEqualTo("mock-id");
        channel.runScheduledPendingTasks();
        SmppPdu delivery = channel.readOutbound();
        assertThat(delivery).isNotNull();
        assertThat(delivery.getCommandId()).isEqualTo(SmppProtocol.DELIVER_SM);
        assertThat(SmppMessageCodec.decode(delivery).get("short_message")).isEqualTo("accepted");
        assertThat(logs.get(logs.size() - 1).getStatus()).isEqualTo(RequestLogStatusEnum.MATCHED);
        channel.finishAndReleaseAll();
    }

    @Test
    void unboundBusinessRequestIsRejected() {
        List<RequestLogEvent> logs = new ArrayList<>();
        EmbeddedChannel channel = new EmbeddedChannel(new SmppChannelHandler(new EndpointRegistry(), 1L,
                logs::add, EndpointResponseResolver.SCENE_ONLY, new SmppSessionManager()));

        assertThat(channel.writeInbound(SmppTestPdus.submit(1, "1", "2", "x"))).isFalse();
        SmppPdu response = channel.readOutbound();

        assertThat(response.getCommandStatus()).isEqualTo(SmppProtocol.ESME_RINVBNDSTS);
        assertThat(logs.get(0).getStatus()).isEqualTo(RequestLogStatusEnum.ERROR);
        channel.finishAndReleaseAll();
    }

    @Test
    void endpointAndSceneMissReturnProtocolErrors() {
        List<RequestLogEvent> logs = new ArrayList<>();
        EndpointRegistry registry = registry("submit_sm", null);
        EmbeddedChannel channel = new EmbeddedChannel(new SmppChannelHandler(registry, 1L, logs::add,
                EndpointResponseResolver.SCENE_ONLY, new SmppSessionManager()));
        channel.writeInbound(SmppTestPdus.bind(1));
        channel.readOutbound();

        channel.writeInbound(SmppTestPdus.empty(SmppProtocol.QUERY_SM, 2));
        assertThat(((SmppPdu) channel.readOutbound()).getCommandStatus()).isEqualTo(SmppProtocol.ESME_RINVCMDID);
        channel.writeInbound(SmppTestPdus.submit(3, "1", "2", "x"));
        assertThat(((SmppPdu) channel.readOutbound()).getCommandStatus()).isEqualTo(SmppProtocol.ESME_RSYSERR);
        assertThat(logs.get(logs.size() - 2).getStatus()).isEqualTo(RequestLogStatusEnum.ENDPOINT_MISS);
        assertThat(logs.get(logs.size() - 1).getStatus()).isEqualTo(RequestLogStatusEnum.SCENE_MISS);
        channel.finishAndReleaseAll();
    }

    @Test
    void inboundDeliveryResponseIsLoggedWithoutReply() {
        List<RequestLogEvent> logs = new ArrayList<>();
        EmbeddedChannel channel = new EmbeddedChannel(new SmppChannelHandler(new EndpointRegistry(), 1L,
                logs::add, EndpointResponseResolver.SCENE_ONLY, new SmppSessionManager()));

        channel.writeInbound(new SmppPdu(SmppProtocol.responseId(SmppProtocol.DELIVER_SM), 0, 8, new byte[]{0}));

        assertThat(channel.outboundMessages().iterator().hasNext()).isFalse();
        assertThat(logs.get(0).getStatus()).isEqualTo(RequestLogStatusEnum.MATCHED);
        channel.finishAndReleaseAll();
    }

    @Test
    void receiverCannotSubmitAndRepeatedBindIsRejected() {
        List<RequestLogEvent> logs = new ArrayList<>();
        EmbeddedChannel channel = new EmbeddedChannel(new SmppChannelHandler(new EndpointRegistry(), 1L,
                logs::add, EndpointResponseResolver.SCENE_ONLY, new SmppSessionManager()));
        channel.writeInbound(SmppTestPdus.bind(SmppProtocol.BIND_RECEIVER, 1));
        channel.readOutbound();

        channel.writeInbound(SmppTestPdus.bind(2));
        assertThat(((SmppPdu) channel.readOutbound()).getCommandStatus()).isEqualTo(SmppProtocol.ESME_RALYBND);
        channel.writeInbound(SmppTestPdus.submit(3, "1", "2", "x"));
        assertThat(((SmppPdu) channel.readOutbound()).getCommandStatus()).isEqualTo(SmppProtocol.ESME_RINVBNDSTS);
        assertThat(logs.get(0).getRequestPayload().get("password")).isEqualTo("***");
        channel.finishAndReleaseAll();
    }

    private EndpointRegistry registry(String command, Map<String, Object> response) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setRoute(values("command_id", command));
        Map<Long, List<SceneEntity>> scenes = new LinkedHashMap<>();
        if (response != null) {
            SceneEntity scene = new SceneEntity();
            scene.setId(2L);
            scene.setEndpointId(1L);
            scene.setPriority(0);
            scene.setCondition(Collections.<String, Object>emptyMap());
            scene.setResponsePayload(response);
            scenes.put(1L, Collections.singletonList(scene));
        }
        EndpointRegistry registry = new EndpointRegistry();
        registry.replace(Collections.singletonList(endpoint), scenes);
        return registry;
    }

    private Map<String, Object> responseWithDelivery() {
        Map<String, Object> delivery = values("short_message", "accepted", "delay_ms", 0);
        return values("command_status", 0, "message_id", "mock-id",
                "deliver_sm", Collections.singletonList(delivery));
    }

    private Map<String, Object> values(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]);
        return result;
    }
}
