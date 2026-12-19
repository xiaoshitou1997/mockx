package io.mockx.service.service.protocol.smpp;

import io.mockx.service.config.RequestContext;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.service.protocol.fault.FaultInjection;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.service.protocol.resolution.ResponseResolution;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelFuture;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.CorruptedFrameException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.mockx.service.service.protocol.smpp.SmppMessageCodec;
import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocol;
import io.mockx.service.service.protocol.smpp.SmppSessionManager;

public class SmppChannelHandler extends SimpleChannelInboundHandler<SmppPdu> {

    private static final Logger log = LoggerFactory.getLogger(SmppChannelHandler.class);

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final SmppSessionManager sessionManager;
    private final AtomicInteger serverSequence = new AtomicInteger(1);
    private boolean bound;
    private int bindCommandId;

    public SmppChannelHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                              EndpointResponseResolver responseResolver, SmppSessionManager sessionManager) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.sessionManager = sessionManager;
    }

    @Override
    public void channelActive(ChannelHandlerContext context) throws Exception {
        sessionManager.connected(context.channel());
        super.channelActive(context);
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) throws Exception {
        sessionManager.disconnected(context.channel());
        super.channelInactive(context);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext context, SmppPdu pdu) {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            tracedChannelRead0(context, pdu);
        } finally {
            RequestContext.clear();
        }
    }

    protected void tracedChannelRead0(ChannelHandlerContext context, SmppPdu pdu) {
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();
        Map<String, Object> request = SmppMessageCodec.decode(pdu);
        request.put("route", route(request.get("command_id")));

        if (SmppProtocol.isResponse(pdu.getCommandId())) {
            record(traceId, null, null, request, Collections.<String, Object>emptyMap(),
                    RequestLogStatusEnum.MATCHED, null, startedNanos);
            return;
        }

        String commandName = SmppProtocol.commandName(pdu.getCommandId());
        if (commandName == null) {
            respond(context, pdu, SmppProtocol.GENERIC_NACK, SmppProtocol.ESME_RINVCMDID,
                    Collections.<String, Object>emptyMap(), request);
            record(traceId, null, null, request, responsePayload(SmppProtocol.ESME_RINVCMDID),
                    RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
            return;
        }

        if (bound && SmppProtocol.isBind(pdu.getCommandId())) {
            Map<String, Object> response = responsePayload(SmppProtocol.ESME_RALYBND);
            respond(context, pdu, SmppProtocol.responseId(pdu.getCommandId()),
                    SmppProtocol.ESME_RALYBND, response, request);
            record(traceId, null, null, request, response, RequestLogStatusEnum.ERROR, null, startedNanos);
            return;
        }

        if (!bound && !SmppProtocol.isBind(pdu.getCommandId())) {
            respond(context, pdu, SmppProtocol.responseId(pdu.getCommandId()), SmppProtocol.ESME_RINVBNDSTS,
                    Collections.<String, Object>emptyMap(), request);
            record(traceId, null, null, request, responsePayload(SmppProtocol.ESME_RINVBNDSTS),
                    RequestLogStatusEnum.ERROR, null, startedNanos);
            return;
        }
        if (bound && requiresTransmitter(pdu.getCommandId()) && bindCommandId == SmppProtocol.BIND_RECEIVER) {
            Map<String, Object> response = responsePayload(SmppProtocol.ESME_RINVBNDSTS);
            respond(context, pdu, SmppProtocol.responseId(pdu.getCommandId()),
                    SmppProtocol.ESME_RINVBNDSTS, response, request);
            record(traceId, null, null, request, response, RequestLogStatusEnum.ERROR, null, startedNanos);
            return;
        }

        EndpointEntity endpoint = resolveEndpoint(commandName);
        boolean automaticControl = isAutomaticControl(pdu.getCommandId());
        if (endpoint == null && automaticControl) {
            Map<String, Object> response = responsePayload(SmppProtocol.ESME_ROK);
            if (SmppProtocol.isBind(pdu.getCommandId())) {
                response.put("system_id", "MockX");
            }
            sendAndUpdateSession(context, pdu, response, request);
            record(traceId, null, null, request, response, RequestLogStatusEnum.MATCHED, null, startedNanos);
            return;
        }
        if (endpoint == null) {
            Map<String, Object> response = responsePayload(SmppProtocol.ESME_RINVCMDID);
            respond(context, pdu, SmppProtocol.responseId(pdu.getCommandId()), SmppProtocol.ESME_RINVCMDID,
                    response, request);
            record(traceId, null, null, request, response, RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
            return;
        }

        Long sceneId = null;
        try {
            ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.SMPP, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), request);
            if (!resolution.hasResponse()) {
                int status = SmppProtocol.isBind(pdu.getCommandId())
                        ? SmppProtocol.ESME_RBINDFAIL : SmppProtocol.ESME_RSYSERR;
                Map<String, Object> response = responsePayload(status);
                respond(context, pdu, SmppProtocol.responseId(pdu.getCommandId()), status, response, request);
                record(traceId, endpoint.getId(), null, request, response,
                        RequestLogStatusEnum.SCENE_MISS, null, startedNanos);
                return;
            }
            sceneId = resolution.getSceneId();
            Map<String, Object> response = resolution.getResponsePayload();
            long delayMs = FaultInjection.consumeDelay(response);
            String fault = FaultInjection.consumeFault(response);
            if (delayMs > 0) {
                Thread.sleep(delayMs);
            }
            if (fault != null) {
                context.close();
                record(traceId, endpoint.getId(), sceneId, request, response,
                        RequestLogStatusEnum.MATCHED, "fault:" + fault, startedNanos);
                return;
            }
            sendAndUpdateSession(context, pdu, response, request);
            scheduleDeliveries(context, response, request);
            record(traceId, endpoint.getId(), sceneId, request, response,
                    RequestLogStatusEnum.MATCHED, null, startedNanos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            context.close();
            record(traceId, endpoint.getId(), sceneId, request, responsePayload(SmppProtocol.ESME_RSYSERR),
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
        } catch (Exception e) {
            Map<String, Object> response = responsePayload(SmppProtocol.ESME_RSYSERR);
            respond(context, pdu, SmppProtocol.responseId(pdu.getCommandId()), SmppProtocol.ESME_RSYSERR,
                    response, request);
            record(traceId, endpoint.getId(), sceneId, request, response,
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        if (cause instanceof CorruptedFrameException) {
            context.writeAndFlush(new SmppPdu(SmppProtocol.GENERIC_NACK, SmppProtocol.ESME_RINVMSGLEN,
                    0, new byte[0])).addListener(future -> context.close());
        } else {
            context.close();
        }
    }

    private void sendAndUpdateSession(ChannelHandlerContext context, SmppPdu requestPdu,
                                      Map<String, Object> response, Map<String, Object> request) {
        int status = SmppProtocol.status(response.get("command_status"), SmppProtocol.ESME_ROK);
        // 状态迁移先于响应可见：writeAndFlush 一旦落 socket，客户端立即可观察——
        // 若先回包后置 bound，快照会竞态读到 open（2026-12-19 SmppMockLoopTest 实证）。
        if (SmppProtocol.isBind(requestPdu.getCommandId()) && status == SmppProtocol.ESME_ROK) {
            bound = true;
            bindCommandId = requestPdu.getCommandId();
            sessionManager.bound(context.channel());
            sessionManager.bindInfo(context.channel(),
                    String.valueOf(request.get("system_id") == null ? "-" : request.get("system_id")),
                    SmppProtocol.commandName(bindCommandId));
        }
        ChannelFuture responseFuture = respond(context, requestPdu, SmppProtocol.responseId(requestPdu.getCommandId()),
                status, response, request);
        if (requestPdu.getCommandId() == SmppProtocol.UNBIND) {
            bound = false;
            responseFuture.addListener(future -> context.close());
        }
    }

    private ChannelFuture respond(ChannelHandlerContext context, SmppPdu requestPdu, int responseCommandId, int status,
                                  Map<String, Object> response, Map<String, Object> request) {
        byte[] body = responseCommandId == SmppProtocol.GENERIC_NACK
                ? new byte[0] : SmppMessageCodec.responseBody(requestPdu.getCommandId(), response, request);
        return context.writeAndFlush(new SmppPdu(responseCommandId, status, requestPdu.getSequenceNumber(), body));
    }

    private void scheduleDeliveries(ChannelHandlerContext context, Map<String, Object> response,
                                    Map<String, Object> request) {
        Object value = response.get("deliver_sm");
        if (!(value instanceof List) || bindCommandId == SmppProtocol.BIND_TRANSMITTER) {
            return;
        }
        for (Object item : (List<?>) value) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<String, Object> delivery = copyMap(item);
            delivery.putIfAbsent("destination_addr", request.get("source_addr"));
            delivery.putIfAbsent("source_addr", request.get("destination_addr"));
            long delayMs = longValue(delivery.get("delay_ms"), 0L);
            context.executor().schedule(() -> {
                if (context.channel().isActive() && bound) {
                    context.writeAndFlush(new SmppPdu(SmppProtocol.DELIVER_SM, SmppProtocol.ESME_ROK,
                            nextSequence(), SmppMessageCodec.deliverBody(delivery)));
                }
            }, Math.max(delayMs, 0L), TimeUnit.MILLISECONDS);
        }
    }

    private EndpointEntity resolveEndpoint(String commandName) {
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            Map<String, Object> route = endpoint.getRoute();
            if (route != null && commandName.equalsIgnoreCase(String.valueOf(route.get("command_id")))) {
                return endpoint;
            }
        }
        return null;
    }

    private boolean isAutomaticControl(int commandId) {
        return SmppProtocol.isBind(commandId) || commandId == SmppProtocol.ENQUIRE_LINK
                || commandId == SmppProtocol.UNBIND;
    }

    private boolean requiresTransmitter(int commandId) {
        return commandId == SmppProtocol.SUBMIT_SM || commandId == SmppProtocol.QUERY_SM
                || commandId == SmppProtocol.CANCEL_SM || commandId == SmppProtocol.REPLACE_SM
                || commandId == SmppProtocol.DATA_SM;
    }

    private Map<String, Object> route(Object commandId) {
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("command_id", commandId);
        return route;
    }

    private Map<String, Object> responsePayload(int commandStatus) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("command_status", commandStatus);
        return response;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> copyMap(Object value) {
        return new LinkedHashMap<>((Map<String, Object>) value);
    }

    private long longValue(Object value, long defaultValue) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return defaultValue;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            log.warn("SMPP delivery numeric field could not be parsed: value={}", value);
            throw new IllegalArgumentException("SMPP delivery numeric field could not be parsed", e);
        }
    }

    private int nextSequence() {
        return serverSequence.updateAndGet(value -> value >= 0x7FFFFFFF ? 1 : value + 1);
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request,
                        Map<String, Object> response, RequestLogStatusEnum status, String error, long startedNanos) {
        Map<String, Object> loggedRequest = new LinkedHashMap<>(request);
        if (loggedRequest.containsKey("password")) {
            loggedRequest.put("password", "***");
        }
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, ProtocolEnum.SMPP,
                loggedRequest, response, status, error,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }
}
