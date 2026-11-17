package io.mockx.protocol.smpp;

import io.mockx.entity.EndpointEntity;
import io.mockx.enums.Protocol;
import io.mockx.protocol.fault.FaultInjection;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.protocol.model.EndpointRegistry;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.mockx.protocol.response.ResponseResolution;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelFuture;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.CorruptedFrameException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class SmppChannelHandler extends SimpleChannelInboundHandler<SmppPdu> {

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
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();
        Map<String, Object> request = SmppMessageCodec.decode(pdu);
        request.put("route", route(request.get("command_id")));

        if (SmppConstants.isResponse(pdu.getCommandId())) {
            record(traceId, null, null, request, Collections.<String, Object>emptyMap(),
                    RequestLogStatus.MATCHED, null, startedNanos);
            return;
        }

        String commandName = SmppConstants.commandName(pdu.getCommandId());
        if (commandName == null) {
            respond(context, pdu, SmppConstants.GENERIC_NACK, SmppConstants.ESME_RINVCMDID,
                    Collections.<String, Object>emptyMap(), request);
            record(traceId, null, null, request, responsePayload(SmppConstants.ESME_RINVCMDID),
                    RequestLogStatus.ENDPOINT_MISS, null, startedNanos);
            return;
        }

        if (bound && SmppConstants.isBind(pdu.getCommandId())) {
            Map<String, Object> response = responsePayload(SmppConstants.ESME_RALYBND);
            respond(context, pdu, SmppConstants.responseId(pdu.getCommandId()),
                    SmppConstants.ESME_RALYBND, response, request);
            record(traceId, null, null, request, response, RequestLogStatus.ERROR, null, startedNanos);
            return;
        }

        if (!bound && !SmppConstants.isBind(pdu.getCommandId())) {
            respond(context, pdu, SmppConstants.responseId(pdu.getCommandId()), SmppConstants.ESME_RINVBNDSTS,
                    Collections.<String, Object>emptyMap(), request);
            record(traceId, null, null, request, responsePayload(SmppConstants.ESME_RINVBNDSTS),
                    RequestLogStatus.ERROR, null, startedNanos);
            return;
        }
        if (bound && requiresTransmitter(pdu.getCommandId()) && bindCommandId == SmppConstants.BIND_RECEIVER) {
            Map<String, Object> response = responsePayload(SmppConstants.ESME_RINVBNDSTS);
            respond(context, pdu, SmppConstants.responseId(pdu.getCommandId()),
                    SmppConstants.ESME_RINVBNDSTS, response, request);
            record(traceId, null, null, request, response, RequestLogStatus.ERROR, null, startedNanos);
            return;
        }

        EndpointEntity endpoint = resolveEndpoint(commandName);
        boolean automaticControl = isAutomaticControl(pdu.getCommandId());
        if (endpoint == null && automaticControl) {
            Map<String, Object> response = responsePayload(SmppConstants.ESME_ROK);
            if (SmppConstants.isBind(pdu.getCommandId())) response.put("system_id", "MockX");
            sendAndUpdateSession(context, pdu, response, request);
            record(traceId, null, null, request, response, RequestLogStatus.MATCHED, null, startedNanos);
            return;
        }
        if (endpoint == null) {
            Map<String, Object> response = responsePayload(SmppConstants.ESME_RINVCMDID);
            respond(context, pdu, SmppConstants.responseId(pdu.getCommandId()), SmppConstants.ESME_RINVCMDID,
                    response, request);
            record(traceId, null, null, request, response, RequestLogStatus.ENDPOINT_MISS, null, startedNanos);
            return;
        }

        Long sceneId = null;
        try {
            ResponseResolution resolution = responseResolver.resolve(Protocol.SMPP, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), request);
            if (!resolution.hasResponse()) {
                int status = SmppConstants.isBind(pdu.getCommandId())
                        ? SmppConstants.ESME_RBINDFAIL : SmppConstants.ESME_RSYSERR;
                Map<String, Object> response = responsePayload(status);
                respond(context, pdu, SmppConstants.responseId(pdu.getCommandId()), status, response, request);
                record(traceId, endpoint.getId(), null, request, response,
                        RequestLogStatus.SCENE_MISS, null, startedNanos);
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
                        RequestLogStatus.MATCHED, "fault:" + fault, startedNanos);
                return;
            }
            sendAndUpdateSession(context, pdu, response, request);
            scheduleDeliveries(context, response, request);
            record(traceId, endpoint.getId(), sceneId, request, response,
                    RequestLogStatus.MATCHED, null, startedNanos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            context.close();
            record(traceId, endpoint.getId(), sceneId, request, responsePayload(SmppConstants.ESME_RSYSERR),
                    RequestLogStatus.ERROR, e.getMessage(), startedNanos);
        } catch (Exception e) {
            Map<String, Object> response = responsePayload(SmppConstants.ESME_RSYSERR);
            respond(context, pdu, SmppConstants.responseId(pdu.getCommandId()), SmppConstants.ESME_RSYSERR,
                    response, request);
            record(traceId, endpoint.getId(), sceneId, request, response,
                    RequestLogStatus.ERROR, e.getMessage(), startedNanos);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        if (cause instanceof CorruptedFrameException) {
            context.writeAndFlush(new SmppPdu(SmppConstants.GENERIC_NACK, SmppConstants.ESME_RINVMSGLEN,
                    0, new byte[0])).addListener(future -> context.close());
        } else {
            context.close();
        }
    }

    private void sendAndUpdateSession(ChannelHandlerContext context, SmppPdu requestPdu,
                                      Map<String, Object> response, Map<String, Object> request) {
        int status = SmppConstants.status(response.get("command_status"), SmppConstants.ESME_ROK);
        ChannelFuture responseFuture = respond(context, requestPdu, SmppConstants.responseId(requestPdu.getCommandId()),
                status, response, request);
        if (SmppConstants.isBind(requestPdu.getCommandId()) && status == SmppConstants.ESME_ROK) {
            bound = true;
            bindCommandId = requestPdu.getCommandId();
            sessionManager.bound(context.channel());
            sessionManager.bindInfo(context.channel(),
                    String.valueOf(request.get("system_id") == null ? "-" : request.get("system_id")),
                    SmppConstants.commandName(bindCommandId));
        }
        if (requestPdu.getCommandId() == SmppConstants.UNBIND) {
            bound = false;
            responseFuture.addListener(future -> context.close());
        }
    }

    private ChannelFuture respond(ChannelHandlerContext context, SmppPdu requestPdu, int responseCommandId, int status,
                                  Map<String, Object> response, Map<String, Object> request) {
        byte[] body = responseCommandId == SmppConstants.GENERIC_NACK
                ? new byte[0] : SmppMessageCodec.responseBody(requestPdu.getCommandId(), response, request);
        return context.writeAndFlush(new SmppPdu(responseCommandId, status, requestPdu.getSequenceNumber(), body));
    }

    private void scheduleDeliveries(ChannelHandlerContext context, Map<String, Object> response,
                                    Map<String, Object> request) {
        Object value = response.get("deliver_sm");
        if (!(value instanceof List) || bindCommandId == SmppConstants.BIND_TRANSMITTER) {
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
                    context.writeAndFlush(new SmppPdu(SmppConstants.DELIVER_SM, SmppConstants.ESME_ROK,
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
        return SmppConstants.isBind(commandId) || commandId == SmppConstants.ENQUIRE_LINK
                || commandId == SmppConstants.UNBIND;
    }

    private boolean requiresTransmitter(int commandId) {
        return commandId == SmppConstants.SUBMIT_SM || commandId == SmppConstants.QUERY_SM
                || commandId == SmppConstants.CANCEL_SM || commandId == SmppConstants.REPLACE_SM
                || commandId == SmppConstants.DATA_SM;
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
        if (value instanceof Number) return ((Number) value).longValue();
        try {
            return value == null ? defaultValue : Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    private int nextSequence() {
        return serverSequence.updateAndGet(value -> value >= 0x7FFFFFFF ? 1 : value + 1);
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request,
                        Map<String, Object> response, RequestLogStatus status, String error, long startedNanos) {
        Map<String, Object> loggedRequest = new LinkedHashMap<>(request);
        if (loggedRequest.containsKey("password")) {
            loggedRequest.put("password", "***");
        }
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, Protocol.SMPP,
                loggedRequest, response, status, error,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }
}
