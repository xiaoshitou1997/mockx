package io.mockx.protocol.http;

import io.mockx.enums.Protocol;
import io.mockx.entity.EndpointEntity;
import io.mockx.util.JsonUtils;
import io.mockx.protocol.fault.FaultInjection;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.mockx.protocol.response.ResponseResolution;
import io.mockx.protocol.model.EndpointRegistry;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.log.RequestLogStatus;
import io.netty.buffer.Unpooled;
import org.apache.commons.lang3.StringUtils;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;

import java.net.InetSocketAddress;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.springframework.util.AntPathMatcher;

public class HttpEndpointHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;

    public HttpEndpointHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink) {
        this(endpointRegistry, serverId, requestLogSink, EndpointResponseResolver.SCENE_ONLY);
    }

    public HttpEndpointHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                               EndpointResponseResolver responseResolver) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest message) {
        QueryStringDecoder decoder = new QueryStringDecoder(message.uri());
        String method = message.method().name();
        String path = decoder.path();
        String clientIp = clientIp(ctx);
        long startedNanos = System.nanoTime();
        String traceId = traceId(message);
        Long endpointId = null;
        Long sceneId = null;

        Map<String, Object> requestPayload = buildRequestPayload(message, decoder, clientIp);
        requestPayload.put("raw_path", path);
        requestPayload.put("method", method);
        requestPayload.put("path", path);
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", method);
        route.put("path", path);
        requestPayload.put("route", route);
        try {
            ResolvedEndpoint re = resolveEndpoint(method, path);
            if (re == null) {
                writeSimple(ctx, message, HttpResponseStatus.NOT_FOUND, "No matching endpoint");
                record(traceId, null, null, requestPayload,
                        simpleResponsePayload(404, "No matching endpoint"), RequestLogStatus.ENDPOINT_MISS, null, startedNanos);
                return;
            }
            EndpointEntity endpoint = re.getEndpoint();
            endpointId = endpoint.getId();

            if (re.getPathVariables() != null && !re.getPathVariables().isEmpty()) {
                requestPayload.put("path_variables", re.getPathVariables());
            }

            String validationError = HttpRequestSchemaValidator.validate(endpoint.getRequestSchema(), requestPayload);
            if (validationError != null) {
                writeSimple(ctx, message, HttpResponseStatus.BAD_REQUEST, validationError);
                record(traceId, endpointId, null, requestPayload,
                        simpleResponsePayload(400, validationError), RequestLogStatus.ERROR, validationError, startedNanos);
                return;
            }

            ResponseResolution resolution = responseResolver.resolve(Protocol.HTTP, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), requestPayload);
            if (!resolution.hasResponse()) {
                Map<String, Object> proxied = proxy(endpoint, message);
                if (proxied != null) {
                    writeSceneResponse(ctx, message, proxied);
                    record(traceId, endpointId, null, requestPayload, proxied,
                            RequestLogStatus.MATCHED, "proxied", startedNanos);
                    return;
                }
                writeSimple(ctx, message, HttpResponseStatus.NOT_FOUND, "No matching scene");
                record(traceId, endpointId, null, requestPayload,
                        simpleResponsePayload(404, "No matching scene"), RequestLogStatus.SCENE_MISS, null, startedNanos);
                return;
            }
            sceneId = resolution.getSceneId();
            Map<String, Object> responsePayload = resolution.getResponsePayload();
            long delayMs = FaultInjection.consumeDelay(responsePayload);
            String fault = FaultInjection.consumeFault(responsePayload);
            applyDelay(delayMs);
            if (fault != null) {
                applyFault(ctx, message, fault);
                record(traceId, endpointId, sceneId, requestPayload, responsePayload,
                        RequestLogStatus.MATCHED, "fault:" + fault, startedNanos);
                return;
            }
            writeSceneResponse(ctx, message, responsePayload);
            record(traceId, endpointId, sceneId, requestPayload, responsePayload,
                    RequestLogStatus.MATCHED, null, startedNanos);
        } catch (Exception e) {
            writeSimple(ctx, message, HttpResponseStatus.INTERNAL_SERVER_ERROR, "Mock error");
            record(traceId, endpointId, sceneId, requestPayload,
                    simpleResponsePayload(500, "Mock error"), RequestLogStatus.ERROR, e.getMessage(), startedNanos);
        }
    }

    private void record(String traceId, Long endpointId, Long sceneId,
                        Map<String, Object> requestPayload, Map<String, Object> responsePayload,
                        RequestLogStatus status, String errorMessage, long startedNanos) {
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, Protocol.HTTP,
                requestPayload, responsePayload, status, errorMessage,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }

    private String traceId(FullHttpRequest message) {
        String traceId = message.headers().get("X-Trace-Id");
        return StringUtils.isBlank(traceId) ? UUID.randomUUID().toString() : traceId.trim();
    }

    private Map<String, Object> simpleResponsePayload(int statusCode, String message) {
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("status_code", statusCode);
        responsePayload.put("body", message);
        return responsePayload;
    }

    private Map<String, Object> buildRequestPayload(FullHttpRequest message, QueryStringDecoder decoder, String clientIp) {
        Map<String, Object> requestPayload = new LinkedHashMap<>();

        Map<String, Object> headers = new LinkedHashMap<>();
        for (Map.Entry<String, String> h : message.headers()) {
            headers.put(h.getKey().toLowerCase(), h.getValue());
        }
        requestPayload.put("headers", headers);

        Map<String, Object> query = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> q : decoder.parameters().entrySet()) {
            List<String> values = q.getValue();
            query.put(q.getKey(), values.size() == 1 ? values.get(0) : values);
        }
        requestPayload.put("query_params", query);

        String bodyText = message.content().toString(StandardCharsets.UTF_8);
        requestPayload.put("body", parseBody(message, bodyText));
        requestPayload.put("client_ip", clientIp);
        return requestPayload;
    }

    private Object parseBody(FullHttpRequest message, String bodyText) {
        if (StringUtils.isEmpty(bodyText)) {
            return null;
        }
        String contentType = message.headers().get(HttpHeaderNames.CONTENT_TYPE, "");
        if (contentType.contains("json")) {
            try {
                return JsonUtils.read(bodyText, Object.class);
            } catch (Exception ignored) {
                return bodyText;
            }
        }
        return bodyText;
    }

    private ResolvedEndpoint resolveEndpoint(String method, String path) {
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            Map<String, Object> route = endpoint.getRoute();
            if (route == null) {
                continue;
            }
            String routeMethod = String.valueOf(route.get("method"));
            if (!method.equalsIgnoreCase(routeMethod)) {
                continue;
            }
            Object routePathValue = route.get("path");
            if (routePathValue == null) {
                continue;
            }
            String routePath = String.valueOf(routePathValue);
            if (PATH_MATCHER.match(routePath, path)) {
                Map<String, String> vars = PATH_MATCHER.extractUriTemplateVariables(routePath, path);
                return new ResolvedEndpoint(endpoint, vars.isEmpty() ? null : vars);
            }
        }
        return null;
    }

    private void writeSceneResponse(ChannelHandlerContext ctx, FullHttpRequest message, Map<String, Object> responsePayload) {
        int status = statusOf(responsePayload);
        Object bodyValue = responsePayload == null ? null : responsePayload.get("body");
        byte[] bodyBytes = serializeBody(bodyValue);

        FullHttpResponse responseMessage = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1,
                HttpResponseStatus.valueOf(status), Unpooled.wrappedBuffer(bodyBytes));

        boolean hasContentType = false;
        Object headersObj = responsePayload != null ? responsePayload.get("headers") : null;
        if (headersObj instanceof Map<?, ?>) {
            Map<?, ?> headers = (Map<?, ?>) headersObj;
            for (Map.Entry<?, ?> h : headers.entrySet()) {
                String name = String.valueOf(h.getKey());
                responseMessage.headers().set(name, String.valueOf(h.getValue()));
                if (name.equalsIgnoreCase("content-type")) {
                    hasContentType = true;
                }
            }
        }
        if (!hasContentType) {
            String ct = bodyValue instanceof String ? "text/plain; charset=UTF-8" : "application/json; charset=UTF-8";
            responseMessage.headers().set(HttpHeaderNames.CONTENT_TYPE, ct);
        }
        responseMessage.headers().set(HttpHeaderNames.CONTENT_LENGTH, bodyBytes.length);
        send(ctx, message, responseMessage);
    }

    private Map<String, Object> proxy(EndpointEntity endpoint, FullHttpRequest request) throws Exception {
        Object baseUrl = endpoint.getRoute() == null ? null : endpoint.getRoute().get("proxyBaseUrl");
        if (baseUrl == null || StringUtils.isBlank(String.valueOf(baseUrl))) {
            return null;
        }
        String target = String.valueOf(baseUrl).replaceAll("/+$", "") + request.uri();
        HttpURLConnection connection = (HttpURLConnection) new URL(target).openConnection();
        connection.setRequestMethod(request.method().name());
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(15000);
        for (Map.Entry<String, String> header : request.headers()) {
            String name = header.getKey();
            if (!HttpHeaderNames.HOST.contentEqualsIgnoreCase(name)
                    && !HttpHeaderNames.CONNECTION.contentEqualsIgnoreCase(name)
                    && !HttpHeaderNames.CONTENT_LENGTH.contentEqualsIgnoreCase(name)) {
                connection.setRequestProperty(name, header.getValue());
            }
        }
        if (request.content().isReadable()) {
            connection.setDoOutput(true);
            connection.getOutputStream().write(io.netty.buffer.ByteBufUtil.getBytes(request.content()));
        }

        int status = connection.getResponseCode();
        InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        byte[] bytes = stream == null ? new byte[0] : readAll(stream);
        Map<String, Object> headers = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> header : connection.getHeaderFields().entrySet()) {
            if (header.getKey() != null && header.getValue() != null && !header.getValue().isEmpty()) {
                headers.put(header.getKey(), header.getValue().get(0));
            }
        }
        connection.disconnect();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status_code", status);
        response.put("headers", headers);
        response.put("body", new String(bytes, StandardCharsets.UTF_8));
        return response;
    }

    private byte[] readAll(InputStream stream) throws Exception {
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private byte[] serializeBody(Object bodyValue) {
        if (bodyValue == null) {
            return new byte[0];
        }
        if (bodyValue instanceof String) {
            return ((String) bodyValue).getBytes(StandardCharsets.UTF_8);
        }
        return JsonUtils.write(bodyValue).getBytes(StandardCharsets.UTF_8);
    }

    private int statusOf(Map<String, Object> responsePayload) {
        Object statusCode = responsePayload != null ? responsePayload.get("status_code") : null;
        if (statusCode instanceof Number) {
            return ((Number) statusCode).intValue();
        }
        return 200;
    }

    private void writeSimple(ChannelHandlerContext ctx, FullHttpRequest message,
                             HttpResponseStatus status, String bodyText) {
        byte[] body = bodyText.getBytes(StandardCharsets.UTF_8);
        FullHttpResponse responseMessage = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status,
                Unpooled.wrappedBuffer(body));
        responseMessage.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8");
        responseMessage.headers().set(HttpHeaderNames.CONTENT_LENGTH, body.length);
        send(ctx, message, responseMessage);
    }

    private void send(ChannelHandlerContext ctx, FullHttpRequest message, FullHttpResponse responseMessage) {
        boolean keepAlive = HttpUtil.isKeepAlive(message);
        if (keepAlive) {
            responseMessage.headers().set(HttpHeaderNames.CONNECTION, "keep-alive");
            ctx.writeAndFlush(responseMessage);
        } else {
            responseMessage.headers().set(HttpHeaderNames.CONNECTION, "close");
            ctx.writeAndFlush(responseMessage).addListener(io.netty.channel.ChannelFutureListener.CLOSE);
        }
    }

    private void applyDelay(long delayMs) {
        if (delayMs <= 0) return;
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void applyFault(ChannelHandlerContext ctx, FullHttpRequest message, String fault) {
        switch (fault) {
            case FaultInjection.FAULT_EMPTY_RESPONSE:
                ctx.writeAndFlush(new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK))
                        .addListener(ChannelFutureListener.CLOSE);
                break;
            case FaultInjection.FAULT_RANDOM_DATA_THEN_CLOSE: {
                byte[] garbage = new byte[64];
                ThreadLocalRandom.current().nextBytes(garbage);
                FullHttpResponse resp = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK,
                        Unpooled.wrappedBuffer(garbage));
                ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
                break;
            }
            case FaultInjection.FAULT_MALFORMED_RESPONSE_CHUNK: {
                FullHttpResponse resp = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK,
                        Unpooled.wrappedBuffer("HTTP/1.1 200 OK\r\nGARBAGE\r\n".getBytes(StandardCharsets.UTF_8)));
                ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
                break;
            }
            case FaultInjection.FAULT_CONNECTION_RESET_BY_PEER:
                ctx.close();
                break;
            default:
                ctx.close();
        }
    }

    private String clientIp(ChannelHandlerContext ctx) {
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress) {
            InetSocketAddress addr = (InetSocketAddress) ctx.channel().remoteAddress();
            return addr.getAddress().getHostAddress();
        }
        return "unknown";
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        ctx.close();
    }
}
