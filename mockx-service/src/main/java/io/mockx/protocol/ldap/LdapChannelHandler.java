package io.mockx.protocol.ldap;

import io.mockx.entity.EndpointEntity;
import io.mockx.enums.Protocol;
import io.mockx.protocol.ProtocolConstants;
import io.mockx.protocol.fault.FaultInjection;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.protocol.model.EndpointRegistry;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.mockx.protocol.response.ResponseResolution;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.CorruptedFrameException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * LDAP 会话处理:bind/search/compare 走 Endpoint 路由 + Scene 裁决,
 * unbind 关闭连接,其余操作统一 unwillingToPerform。
 */
public class LdapChannelHandler extends SimpleChannelInboundHandler<byte[]> {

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
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();

        LdapMessage message;
        try {
            message = LdapBerCodec.decode(frame);
        } catch (Exception e) {
            context.close();
            record(traceId, null, null, Collections.<String, Object>emptyMap(),
                    Collections.<String, Object>emptyMap(), RequestLogStatus.ERROR, e.getMessage(), startedNanos);
            return;
        }
        if (message == null) {
            return;
        }

        Map<String, Object> request = buildRequestFields(message);
        int operationTag = message.getOperationTag();

        if (operationTag == LdapConstants.UNBIND_REQUEST) {
            record(traceId, null, null, request, Collections.<String, Object>emptyMap(),
                    RequestLogStatus.MATCHED, null, startedNanos);
            context.close();
            return;
        }

        String operationName = LdapConstants.operationName(operationTag);
        if (operationName == null) {
            respond(context, message, LdapConstants.responseTag(operationTag), unwillingPayload());
            record(traceId, null, null, request, unwillingPayload(), RequestLogStatus.ENDPOINT_MISS,
                    null, startedNanos);
            return;
        }

        if (!bound && operationTag != LdapConstants.BIND_REQUEST) {
            Map<String, Object> response = errorPayload(LdapConstants.INSUFFICIENT_ACCESS_RIGHTS);
            respond(context, message, LdapConstants.responseTag(operationTag), response);
            record(traceId, null, null, request, response, RequestLogStatus.ERROR, null, startedNanos);
            return;
        }

        EndpointEntity endpoint = resolveEndpoint(operationName);
        if (endpoint == null) {
            if (operationTag == LdapConstants.BIND_REQUEST) {
                Map<String, Object> response = errorPayload(LdapConstants.INVALID_CREDENTIALS);
                respond(context, message, LdapConstants.BIND_RESPONSE, response);
                record(traceId, null, null, request, response, RequestLogStatus.ENDPOINT_MISS,
                        null, startedNanos);
                return;
            }
            Map<String, Object> response = unwillingPayload();
            respond(context, message, LdapConstants.responseTag(operationTag), response);
            record(traceId, null, null, request, response, RequestLogStatus.ENDPOINT_MISS, null, startedNanos);
            return;
        }

        Long sceneId = null;
        try {
            ResponseResolution resolution = responseResolver.resolve(Protocol.LDAP, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), request);
            if (!resolution.hasResponse()) {
                Map<String, Object> response = operationTag == LdapConstants.BIND_REQUEST
                        ? errorPayload(LdapConstants.INVALID_CREDENTIALS) : unwillingPayload();
                respond(context, message, LdapConstants.responseTag(operationTag), response);
                record(traceId, endpoint.getId(), null, request, response, RequestLogStatus.SCENE_MISS,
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
                record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatus.MATCHED,
                        ProtocolConstants.FAULT_PREFIX + fault, startedNanos);
                return;
            }
            respond(context, message, LdapConstants.responseTag(operationTag), response);
            if (operationTag == LdapConstants.BIND_REQUEST
                    && LdapConstants.resultCode(response.get("result_code"), LdapConstants.SUCCESS)
                            == LdapConstants.SUCCESS) {
                bound = true;
                sessionManager.bound(context.channel(), String.valueOf(request.get("name")));
            }
            record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatus.MATCHED,
                    null, startedNanos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            context.close();
            record(traceId, endpoint.getId(), sceneId, request, errorPayload(LdapConstants.OPERATIONS_ERROR),
                    RequestLogStatus.ERROR, e.getMessage(), startedNanos);
        } catch (Exception e) {
            Map<String, Object> response = errorPayload(LdapConstants.OTHER);
            respond(context, message, LdapConstants.responseTag(operationTag), response);
            record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatus.ERROR,
                    e.getMessage(), startedNanos);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        if (cause instanceof CorruptedFrameException) {
            // BER 帧错误:发一条 protocolError 的 Notice of Disconnection 后断开
            try {
                byte[] disconnect = LdapBerCodec.encodeResponse(1, LdapConstants.EXTENDED_REQUEST,
                        Collections.<String, Object>singletonMap("result_code",
                                (Object) LdapConstants.PROTOCOL_ERROR));
                context.writeAndFlush(disconnect).addListener(future -> context.close());
                return;
            } catch (Exception ignored) {
                context.close();
                return;
            }
        }
        context.close();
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
        request.put("operation", LdapConstants.operationName(message.getOperationTag()));
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("operation", LdapConstants.operationName(message.getOperationTag()));
        request.put(ProtocolConstants.ROUTE, route);
        return request;
    }

    private Map<String, Object> errorPayload(int resultCode) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("result_code", resultCode);
        return response;
    }

    private Map<String, Object> unwillingPayload() {
        return errorPayload(LdapConstants.UNWILLING_TO_PERFORM);
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request,
                        Map<String, Object> response, RequestLogStatus status, String error, long startedNanos) {
        Map<String, Object> loggedRequest = new LinkedHashMap<>(request);
        if (loggedRequest.containsKey("password")) {
            loggedRequest.put("password", "***");
        }
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, Protocol.LDAP,
                loggedRequest, response, status, error,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }
}
