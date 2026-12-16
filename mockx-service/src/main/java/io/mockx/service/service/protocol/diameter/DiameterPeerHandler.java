package io.mockx.service.service.protocol.diameter;

import io.mockx.service.config.RequestContext;
import io.mockx.service.service.protocol.fault.FaultActions;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.service.protocol.fault.FaultInjection;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.service.protocol.resolution.ResponseResolution;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.service.protocol.diameter.codec.DiameterMessage;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.SimpleChannelInboundHandler;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import io.mockx.service.service.protocol.diameter.DiameterSessionManager;

public class DiameterPeerHandler extends SimpleChannelInboundHandler<DiameterMessage> {
    public static final int CMD_CER = 257;
    public static final int CMD_DWR = 280;
    public static final int CMD_DPR = 282;
    public static final int RESULT_SUCCESS = 2001;
    public static final int RESULT_COMMAND_UNSUPPORTED = 3001;
    public static final int RESULT_UNABLE_TO_DELIVER = 3002;


    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final DiameterSessionManager sessionManager;

    public DiameterPeerHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink) {
        this(endpointRegistry, serverId, requestLogSink, EndpointResponseResolver.SCENE_ONLY);
    }

    public DiameterPeerHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                               EndpointResponseResolver responseResolver) {
        this(endpointRegistry, serverId, requestLogSink, responseResolver, null);
    }

    public DiameterPeerHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                               EndpointResponseResolver responseResolver, DiameterSessionManager sessionManager) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.sessionManager = sessionManager;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        if (sessionManager != null) {
            sessionManager.connected(ctx.channel());
        }
        super.channelActive(ctx);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        if (sessionManager != null) {
            sessionManager.disconnected(ctx.channel());
        }
        super.channelInactive(ctx);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DiameterMessage message) {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            tracedChannelRead0(ctx, message);
        } finally {
            RequestContext.clear();
        }
    }

    protected void tracedChannelRead0(ChannelHandlerContext ctx, DiameterMessage message) {
        if (!message.isRequest()) {
            recordAnswer(message);
            return;
        }
        switch (message.getCommandCode()) {
            case DiameterPeerHandler.CMD_CER:
                if (sessionManager != null) {
                    sessionManager.capabilities(ctx.channel(),
                            String.valueOf(message.avp("Origin-Host")),
                            String.valueOf(message.avp("Origin-Realm")));
                }
                ctx.writeAndFlush(buildCapabilitiesAnswer(message));
                break;
            case DiameterPeerHandler.CMD_DWR:
                ctx.writeAndFlush(buildWatchdogAnswer(message));
                break;
            case DiameterPeerHandler.CMD_DPR:
                ctx.writeAndFlush(buildDisconnectAnswer(message))
                        .addListener(ChannelFutureListener.CLOSE);
                break;
            default:
                handleBusiness(ctx, message);
                break;
        }
    }

    private void handleBusiness(ChannelHandlerContext ctx, DiameterMessage message) {
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();
        Map<String, Object> requestPayload = new LinkedHashMap<>();
        requestPayload.put("session_id", message.avp("Session-Id"));
        requestPayload.put("origin_host", message.avp("Origin-Host"));
        requestPayload.put("origin_realm", message.avp("Origin-Realm"));
        requestPayload.put("avps", new LinkedHashMap<>(message.getAvps()));
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("command_code", message.getCommandCode());
        route.put("application_id", message.getApplicationId());
        requestPayload.put("route", route);

        Long endpointId = null;
        Long sceneId = null;
        try {
            EndpointEntity endpoint = resolveEndpoint(message);
            if (endpoint == null) {
                Map<String, Object> responsePayload = resultCodePayload(DiameterPeerHandler.RESULT_COMMAND_UNSUPPORTED);
                ctx.writeAndFlush(baseAnswer(message, DiameterPeerHandler.RESULT_COMMAND_UNSUPPORTED));
                record(traceId, null, null, requestPayload, responsePayload,
                        RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
                return;
            }
            endpointId = endpoint.getId();
            ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.DIAMETER, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), requestPayload);
            if (!resolution.hasResponse()) {
                Map<String, Object> responsePayload = resultCodePayload(DiameterPeerHandler.RESULT_UNABLE_TO_DELIVER);
                ctx.writeAndFlush(baseAnswer(message, DiameterPeerHandler.RESULT_UNABLE_TO_DELIVER));
                record(traceId, endpointId, null, requestPayload, responsePayload,
                        RequestLogStatusEnum.SCENE_MISS, null, startedNanos);
                return;
            }
            sceneId = resolution.getSceneId();
            Map<String, Object> responsePayload = resolution.getResponsePayload();
            long delayMs = FaultInjection.consumeDelay(responsePayload);
            String fault = FaultInjection.consumeFault(responsePayload);
            if (delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
            }
            if (fault != null) {
                FaultActions.applyNettyFault(ctx, fault);
                record(traceId, endpointId, sceneId, requestPayload, responsePayload,
                        RequestLogStatusEnum.MATCHED, "fault:" + fault, startedNanos);
                return;
            }
            ctx.writeAndFlush(buildBusinessAnswer(message, responsePayload));
            record(traceId, endpointId, sceneId, requestPayload, responsePayload,
                    RequestLogStatusEnum.MATCHED, null, startedNanos);
        } catch (RuntimeException e) {
            record(traceId, endpointId, sceneId, requestPayload, null,
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
            throw e;
        }
    }

    private void record(String traceId, Long endpointId, Long sceneId,
                        Map<String, Object> requestPayload, Map<String, Object> responsePayload,
                        RequestLogStatusEnum status, String errorMessage, long startedNanos) {
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, ProtocolEnum.DIAMETER,
                requestPayload, responsePayload, status, errorMessage,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }

    private void recordAnswer(DiameterMessage message) {
        String traceId = UUID.randomUUID().toString();
        Map<String, Object> answerPayload = new LinkedHashMap<>();
        answerPayload.put("command_code", message.getCommandCode());
        answerPayload.put("application_id", message.getApplicationId());
        answerPayload.put("Result-Code", message.avp("Result-Code"));
        answerPayload.put("avps", new LinkedHashMap<>(message.getAvps()));
        requestLogSink.record(new RequestLogEvent(traceId, serverId, null, null, ProtocolEnum.DIAMETER,
                answerPayload, answerPayload, RequestLogStatusEnum.MATCHED, "answer-received", 0L));
    }

    private Map<String, Object> resultCodePayload(long resultCode) {
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("Result-Code", resultCode);
        return responsePayload;
    }

    @SuppressWarnings("unchecked")
    private DiameterMessage buildBusinessAnswer(DiameterMessage message, Map<String, Object> responsePayload) {
        DiameterMessage responseMessage = baseAnswer(message, DiameterPeerHandler.RESULT_SUCCESS);
        if (responsePayload == null) {
            return responseMessage;
        }
        if (responsePayload.get("Result-Code") instanceof Number) {
            Number rc = (Number) responsePayload.get("Result-Code");
            responseMessage.putAvp("Result-Code", rc.longValue());
        }
        if (responsePayload.get("Origin-Host") != null) {
            responseMessage.putAvp("Origin-Host", responsePayload.get("Origin-Host"));
        }
        if (responsePayload.get("Origin-Realm") != null) {
            responseMessage.putAvp("Origin-Realm", responsePayload.get("Origin-Realm"));
        }
        if (responsePayload.get("avps") instanceof Map<?, ?>) {
            Map<?, ?> avps = (Map<?, ?>) responsePayload.get("avps");
            for (Map.Entry<?, ?> entry : avps.entrySet()) {
                responseMessage.putAvp(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return responseMessage;
    }

    private DiameterMessage baseAnswer(DiameterMessage message, int resultCode) {
        DiameterMessage responseMessage = new DiameterMessage();
        responseMessage.setVersion(1);
        responseMessage.setFlags(message.getFlags() & ~DiameterMessage.FLAG_REQUEST);
        responseMessage.setCommandCode(message.getCommandCode());
        responseMessage.setApplicationId(message.getApplicationId());
        responseMessage.setHopByHopId(message.getHopByHopId());
        responseMessage.setEndToEndId(message.getEndToEndId());
        if (message.avp("Session-Id") != null) {
            responseMessage.putAvp("Session-Id", message.avp("Session-Id"));
        }
        responseMessage.putAvp("Result-Code", (long) resultCode);
        responseMessage.putAvp("Origin-Host", originHost());
        responseMessage.putAvp("Origin-Realm", originRealm());
        return responseMessage;
    }

    private DiameterMessage buildCapabilitiesAnswer(DiameterMessage message) {
        DiameterMessage responseMessage = baseAnswer(message, DiameterPeerHandler.RESULT_SUCCESS);
        responseMessage.putAvp("Host-IP-Address", "127.0.0.1");
        responseMessage.putAvp("Vendor-Id", 0L);
        responseMessage.putAvp("Product-Name", "MockX");
        responseMessage.putAvp("Origin-State-Id", (long) (System.currentTimeMillis() / 1000));
        if (message.avp("Auth-Application-Id") != null) {
            responseMessage.putAvp("Auth-Application-Id", message.avp("Auth-Application-Id"));
        }
        return responseMessage;
    }

    private DiameterMessage buildWatchdogAnswer(DiameterMessage message) {
        DiameterMessage responseMessage = baseAnswer(message, DiameterPeerHandler.RESULT_SUCCESS);
        responseMessage.putAvp("Origin-State-Id", (long) (System.currentTimeMillis() / 1000));
        return responseMessage;
    }

    private DiameterMessage buildDisconnectAnswer(DiameterMessage message) {
        return baseAnswer(message, DiameterPeerHandler.RESULT_SUCCESS);
    }

    private EndpointEntity resolveEndpoint(DiameterMessage message) {
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            if (endpoint.getRoute() == null) {
                continue;
            }
            Map<String, Object> route = endpoint.getRoute();
            long cmd = toLong(route.get("command_code"));
            long appId = toLong(route.get("application_id"));
            if (cmd == message.getCommandCode() && appId == message.getApplicationId()) {
                return endpoint;
            }
        }
        return null;
    }

    private long toLong(Object value) {
        if (value instanceof Number) {
            Number n = (Number) value;
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String originHost() {
        return "mockx-" + serverId + ".mockx.local";
    }

    private String originRealm() {
        return "mockx.local";
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        ctx.close();
    }
}
