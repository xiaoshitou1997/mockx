package io.mockx.service.service.protocol.websocket;

import io.mockx.service.config.RequestContext;
import org.springframework.util.AntPathMatcher;
import io.mockx.service.service.protocol.fault.FaultActions;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.service.protocol.fault.FaultInjection;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.service.protocol.resolution.ResponseResolution;
import io.mockx.common.util.JsonUtils;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.group.ChannelGroup;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PongWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketServerHandshakerFactory;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;


final class WebSocketEndpointHandler extends SimpleChannelInboundHandler<Object> {

    private static final Logger log = LoggerFactory.getLogger(WebSocketEndpointHandler.class);

    private static final AttributeKey<String> PATH = AttributeKey.valueOf("mockx.ws.path");
    private static final AttributeKey<Map<String, Object>> HANDSHAKE_META = AttributeKey.valueOf("mockx.ws.meta");
    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final ChannelGroup clients;

    WebSocketEndpointHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                             EndpointResponseResolver responseResolver, ChannelGroup clients) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.clients = clients;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Object message) throws Exception {
        if (message instanceof FullHttpRequest) {
            handshake(ctx, (FullHttpRequest) message);
        } else if (message instanceof WebSocketFrame) {
            frame(ctx, (WebSocketFrame) message);
        }
    }

    private void handshake(ChannelHandlerContext ctx, FullHttpRequest request) {
        if (!"websocket".equalsIgnoreCase(request.headers().get(HttpHeaderNames.UPGRADE))) {
            ctx.close();
            return;
        }
        QueryStringDecoder queryDecoder = new QueryStringDecoder(request.uri());
        String path = queryDecoder.path();
        if (resolve(path) == null) {
            ctx.close();
            return;
        }
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("query_params", queryParams(queryDecoder));
        Map<String, Object> hdrs = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : request.headers()) {
            hdrs.put(entry.getKey(), entry.getValue());
        }
        meta.put("headers", hdrs);
        String scheme = ctx.pipeline().get("ssl") == null ? "ws" : "wss";
        String location = scheme + "://" + request.headers().get(HttpHeaderNames.HOST) + request.uri();
        WebSocketServerHandshaker handshaker = new WebSocketServerHandshakerFactory(location, null, true).newHandshaker(request);
        if (handshaker == null) {
            WebSocketServerHandshakerFactory.sendUnsupportedVersionResponse(ctx.channel());
        }
        else {
            ctx.channel().attr(PATH).set(path);
            ctx.channel().attr(HANDSHAKE_META).set(meta);
            handshaker.handshake(ctx.channel(), request);
            clients.add(ctx.channel());
        }
    }

    private void frame(ChannelHandlerContext ctx, WebSocketFrame frame) throws Exception {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            tracedFrame(ctx, frame);
        } finally {
            RequestContext.clear();
        }
    }

    private void tracedFrame(ChannelHandlerContext ctx, WebSocketFrame frame) throws Exception {
        if (frame instanceof CloseWebSocketFrame) {
            ctx.close();
            return;
        }
        if (frame instanceof PingWebSocketFrame) {
            ctx.writeAndFlush(new PongWebSocketFrame(frame.content().retain()));
            return;
        }
        if (!(frame instanceof TextWebSocketFrame) && !(frame instanceof BinaryWebSocketFrame)) {
            return;
        }
        String path = ctx.channel().attr(PATH).get();
        Map<String, Object> meta = ctx.channel().attr(HANDSHAKE_META).get();
        EndpointEntity endpoint = resolve(path);
        if (endpoint == null) {
            ctx.close();
            return;
        }
        long started = System.nanoTime();
        String traceId = UUID.randomUUID().toString();
        boolean isText = frame instanceof TextWebSocketFrame;
        Object body;
        try {
            body = isText ? parse(((TextWebSocketFrame) frame).text())
                    : Base64.getEncoder().encodeToString(ByteBufUtil.getBytes(frame.content()));
        } catch (IllegalArgumentException e) {
            record(traceId, endpoint.getId(), null, new LinkedHashMap<>(), null,
                    RequestLogStatusEnum.ERROR, e.getMessage(), started);
            ctx.close();
            return;
        }
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("path", path);
        request.put("payload", body);
        request.put("frame_type", isText ? "text" : "binary");
        request.put("route", route(path));
        if (meta != null) {
            request.put("query_params", meta.get("query_params"));
            request.put("headers", meta.get("headers"));
        }
        Long sceneId = null;
        try {
            ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.WEBSOCKET, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), request);
            if (!resolution.hasResponse()) {
                record(traceId, endpoint.getId(), null, request, null, RequestLogStatusEnum.SCENE_MISS, null, started);
                return;
            }
            sceneId = resolution.getSceneId();
            Map<String, Object> response = resolution.getResponsePayload();
            long delay = FaultInjection.consumeDelay(response);
            String fault = FaultInjection.consumeFault(response);
            if (delay > 0) {
                Thread.sleep(delay);
            }
            if (fault != null) {
                FaultActions.applyNettyFault(ctx, fault);
                record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatusEnum.MATCHED, "fault:" + fault, started);
                return;
            }
            WebSocketFrame outbound = buildResponseFrame(response);
            if (Boolean.TRUE.equals(response.get("broadcast"))) {
                clients.writeAndFlush(outbound);
            }
            else ctx.writeAndFlush(outbound);
            record(traceId, endpoint.getId(), sceneId, request, response, RequestLogStatusEnum.MATCHED, null, started);
        } catch (Exception e) {
            record(traceId, endpoint.getId(), sceneId, request, null, RequestLogStatusEnum.ERROR, e.getMessage(), started);
            throw e;
        }
    }

    private WebSocketFrame buildResponseFrame(Map<String, Object> response) {
        if (response.get("binary_base64") != null) {
            byte[] binary = Base64.getDecoder().decode(String.valueOf(response.get("binary_base64")));
            return new BinaryWebSocketFrame(Unpooled.wrappedBuffer(binary));
        }
        return new TextWebSocketFrame(text(response.get("payload") == null ? response.get("body") : response.get("payload")));
    }

    private EndpointEntity resolve(String path) {
        AntPathMatcher matcher = new AntPathMatcher();
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            if (endpoint.getRoute() != null && path != null) {
                String pattern = String.valueOf(endpoint.getRoute().get("path"));
                if (path.equals(pattern) || matcher.match(pattern, path)) {
                    return endpoint;
                }
            }
        }
        return null;
    }

    private Map<String, Object> route(String path) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("path", path);
        return value;
    }

    private Map<String, Object> queryParams(QueryStringDecoder decoder) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : decoder.parameters().entrySet()) {
            result.put(entry.getKey(), entry.getValue().size() == 1 ? entry.getValue().get(0) : entry.getValue());
        }
        return result;
    }

    private Object parse(String text) {
        try {
            return JsonUtils.read(text, Object.class);
        } catch (Exception e) {
            log.warn("WebSocket text frame is not valid JSON: cause={}", e.getClass().getSimpleName());
            throw new IllegalArgumentException("WebSocket frame is not valid JSON");
        }
    }

    private String text(Object value) {
        return value instanceof String ? (String) value : JsonUtils.write(value);
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request, Map<String, Object> response,
                        RequestLogStatusEnum status, String error, long started) {
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, ProtocolEnum.WEBSOCKET, request, response,
                status, error, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)));
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        clients.remove(ctx.channel());
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        ctx.close();
    }
}
