package io.mockx.service.service.protocol.ldap;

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
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.CorruptedFrameException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import io.mockx.service.service.protocol.ldap.LdapBerCodec;

import io.mockx.service.service.protocol.ldap.LdapMessage;
import io.mockx.service.service.protocol.ldap.LdapProtocol;
import io.mockx.service.service.protocol.ldap.LdapSessionManager;

public class LdapChannelHandler extends SimpleChannelInboundHandler<byte[]> {

    private static final Logger log = LoggerFactory.getLogger(LdapChannelHandler.class);

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final LdapSessionManager sessionManager;

    private boolean bound;

    public LdapChannelHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                              EndpointResponseResolver responseResolver, LdapSessionManager sessionManager) {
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
    protected void channelRead0(ChannelHandlerContext context, byte[] frame) {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            tracedChannelRead0(context, frame);
        } finally {
            RequestContext.clear();
        }
    }

    protected void tracedChannelRead0(ChannelHandlerContext context, byte[] frame) {
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();

        LdapMessage message;
        try {
            message = LdapBerCodec.decode(frame);
        } catch (Exception e) {
            log.warn("LDAP request could not be decoded: cause={}", e.getClass().getSimpleName());
            respondProtocolError(context);
            record(traceId, null, null, Collections.<String, Object>emptyMap(),
                    Collections.<String, Object>emptyMap(), RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
            return;
        }
        if (message == null) {
            return;
        }

        Map<String, Object> request = buildRequestFields(message);
        int operationTag = message.getOperationTag();

        if (operationTag == LdapProtocol.UNBIND_REQUEST) {
            record(traceId, null, null, request, Collections.<String, Object>emptyMap(),
                    RequestLogStatusEnum.MATCHED, null, startedNanos);
            context.close();
            return;
        }

        String operationName = LdapProtocol.operationName(operationTag);
        if (operationName == null) {
            respond(context, message, LdapProtocol.responseTag(operationTag), unwillingPayload());
            record(traceId, null, null, request, unwillingPayload(), RequestLogStatusEnum.ENDPOINT_MISS,
                    null, startedNanos);
            return;
        }

        if (!bound && operationTag != LdapProtocol.BIND_REQUEST) {
            Map<String, Object> response = errorPayload(LdapProtocol.INSUFFICIENT_ACCESS_RIGHTS);
            respond(context, message, LdapProtocol.responseTag(operationTag), response);
            record(traceId, null, null, request, response, RequestLogStatusEnum.ERROR, null, startedNanos);
            return;
        }

        EndpointEntity endpoint = resolveEndpoint(operationName);
        if (endpoint == null) {
            if (operationTag == LdapProtocol.BIND_REQUEST) {
                Map<String, Object> response = errorPayload(LdapProtocol.INVALID_CREDENTIALS);
                respond(context, message, LdapProtocol.BIND_RESPONSE, response);
                record(traceId, null, null, request, response, RequestLogStatusEnum.ENDPOINT_MISS,
                        null, startedNanos);
                return;
            }
            Map<String, Object> response = unwillingPayload();
            respond(context, message, LdapProtocol.responseTag(operationTag), response);
            record(traceId, null, null, request, response, RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
            return;
        }

        Long sceneId = null;
        try {
            ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.LDAP, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), request);
            if (!resolution.hasResponse()) {
                Map<String, Object> response = operationTag == LdapProtocol.BIND_REQUEST
                        ? errorPayload(LdapProtocol.INVALID_CREDENTIALS) : unwillingPayload();
                respond(context, message, LdapProtocol.responseTag(operationTag), response);
                record(traceId, endpoint.getId(), null, request, response, RequestLogStatusEnum.SCENE_MISS,
                        null, startedNanos);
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
                record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatusEnum.MATCHED,
                        RequestLogEvent.FAULT_PREFIX + fault, startedNanos);
                return;
            }
            respond(context, message, LdapProtocol.responseTag(operationTag), response);
            if (operationTag == LdapProtocol.BIND_REQUEST
                    && LdapProtocol.resultCode(response.get("result_code"), LdapProtocol.SUCCESS)
                            == LdapProtocol.SUCCESS) {
                bound = true;
                sessionManager.bound(context.channel(), String.valueOf(request.get("name")));
            }
            record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatusEnum.MATCHED,
                    null, startedNanos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            context.close();
            record(traceId, endpoint.getId(), sceneId, request, errorPayload(LdapProtocol.OPERATIONS_ERROR),
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
        } catch (Exception e) {
            Map<String, Object> response = errorPayload(LdapProtocol.OTHER);
            respond(context, message, LdapProtocol.responseTag(operationTag), response);
            record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatusEnum.ERROR,
                    e.getMessage(), startedNanos);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        if (cause instanceof CorruptedFrameException) {
            respondProtocolError(context);
            return;
        }
        context.close();
    }

    private void respondProtocolError(ChannelHandlerContext context) {
        try {
            byte[] disconnect = LdapBerCodec.encodeResponse(1, LdapProtocol.EXTENDED_REQUEST,
                    Collections.<String, Object>singletonMap("result_code",
                            (Object) LdapProtocol.PROTOCOL_ERROR));
            context.writeAndFlush(disconnect).addListener(future -> context.close());
        } catch (Exception e) {
            log.warn("LDAP protocolError notice could not be sent: cause={}", e.getClass().getSimpleName());
            context.close();
        }
    }

    private void respond(ChannelHandlerContext context, LdapMessage request, int responseTag,
                         Map<String, Object> response) {
        byte[] encoded = LdapBerCodec.encodeResponse(request.getMessageId(), request.getOperationTag(), response);
        context.writeAndFlush(Unpooled.wrappedBuffer(encoded));
    }

    private EndpointEntity resolveEndpoint(String operationName) {
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            Map<String, Object> route = endpoint.getRoute();
            if (route != null && operationName.equalsIgnoreCase(String.valueOf(route.get("operation")))) {
                return endpoint;
            }
        }
        return null;
    }

    private Map<String, Object> buildRequestFields(LdapMessage message) {
        Map<String, Object> request = new LinkedHashMap<>(message.getFields() == null
                ? Collections.<String, Object>emptyMap() : message.getFields());
        request.put("operation", LdapProtocol.operationName(message.getOperationTag()));
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("operation", LdapProtocol.operationName(message.getOperationTag()));
        request.put(RequestLogEvent.ROUTE, route);
        return request;
    }

    private Map<String, Object> errorPayload(int resultCode) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("result_code", resultCode);
        return response;
    }

    private Map<String, Object> unwillingPayload() {
        return errorPayload(LdapProtocol.UNWILLING_TO_PERFORM);
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request,
                        Map<String, Object> response, RequestLogStatusEnum status, String error, long startedNanos) {
        Map<String, Object> loggedRequest = new LinkedHashMap<>(request);
        if (loggedRequest.containsKey("password")) {
            loggedRequest.put("password", "***");
        }
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, ProtocolEnum.LDAP,
                loggedRequest, response, status, error,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }
}
