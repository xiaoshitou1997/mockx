package io.mockx.service.service.protocol.http;

import io.mockx.service.config.RequestContext;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.common.util.JsonUtils;
import io.mockx.service.service.protocol.fault.FaultInjection;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.service.protocol.resolution.ResponseResolution;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.netty.buffer.Unpooled;
import org.apache.commons.lang3.StringUtils;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.buffer.ByteBufUtil;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import io.mockx.service.service.protocol.http.HttpRequestSchemaValidator;
import io.mockx.service.service.protocol.http.ResolvedEndpoint;

public class HttpEndpointHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private static final Logger log = LoggerFactory.getLogger(HttpEndpointHandler.class);

    private static final long PROXY_CONNECT_TIMEOUT_MILLIS = 5_000L;
    private static final long PROXY_READ_TIMEOUT_MILLIS = 15_000L;

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final RestClient proxyClient = buildProxyClient();

    private static RestClient buildProxyClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(java.net.HttpURLConnection connection, String httpMethod) throws IOException {
                super.prepareConnection(connection, httpMethod);
                connection.setInstanceFollowRedirects(false);
            }
        };
        factory.setConnectTimeout(java.time.Duration.ofMillis(PROXY_CONNECT_TIMEOUT_MILLIS));
        factory.setReadTimeout(java.time.Duration.ofMillis(PROXY_READ_TIMEOUT_MILLIS));
        return RestClient.builder().requestFactory(factory).build();
    }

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
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            tracedChannelRead0(ctx, message);
        } finally {
            RequestContext.clear();
        }
    }

    protected void tracedChannelRead0(ChannelHandlerContext ctx, FullHttpRequest message) {
        QueryStringDecoder decoder = new QueryStringDecoder(message.uri());
        String method = message.method().name();
        String path = decoder.path();
        long startedNanos = System.nanoTime();
        String traceId = traceId(message);

        Map<String, Object> requestPayload;
        try {
            requestPayload = buildRequestPayload(message, decoder, clientIp(ctx));
        } catch (IllegalArgumentException e) {
            writeSimple(ctx, message, HttpResponseStatus.BAD_REQUEST, "Malformed JSON request body");
            record(traceId, null, null, new LinkedHashMap<>(),
                    simpleResponsePayload(400, "Malformed JSON request body"), RequestLogStatusEnum.ERROR,
                    e.getMessage(), startedNanos);
            return;
        }
        requestPayload.put("raw_path", path);
        requestPayload.put("method", method);
        requestPayload.put("path", path);
        requestPayload.put("route", route(method, path));
        try {
            handleRequest(ctx, message, method, path, requestPayload, traceId, startedNanos);
        } catch (Exception e) {
            log.error("HTTP mock request failed: path={}, traceId={}", path, traceId, e);
            writeSimple(ctx, message, HttpResponseStatus.INTERNAL_SERVER_ERROR, "Mock error");
            record(traceId, null, null, requestPayload,
                    simpleResponsePayload(500, "Mock error"), RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
        }
    }

    private void handleRequest(ChannelHandlerContext ctx, FullHttpRequest message, String method, String path,
                               Map<String, Object> requestPayload, String traceId, long startedNanos) throws Exception {
        ResolvedEndpoint re = resolveEndpoint(method, path);
        if (re == null) {
            writeSimple(ctx, message, HttpResponseStatus.NOT_FOUND, "No matching endpoint");
            record(traceId, null, null, requestPayload,
                    simpleResponsePayload(404, "No matching endpoint"), RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
            return;
        }
        EndpointEntity endpoint = re.getEndpoint();
        if (re.getPathVariables() != null && !re.getPathVariables().isEmpty()) {
            requestPayload.put("path_variables", re.getPathVariables());
        }
        String validationError = HttpRequestSchemaValidator.validate(endpoint.getRequestSchema(), requestPayload);
        if (validationError != null) {
            writeSimple(ctx, message, HttpResponseStatus.BAD_REQUEST, validationError);
            record(traceId, endpoint.getId(), null, requestPayload,
                    simpleResponsePayload(400, validationError), RequestLogStatusEnum.ERROR, validationError, startedNanos);
            return;
        }
        writeResolved(ctx, message, endpoint, requestPayload, traceId, startedNanos);
    }

    private void writeResolved(ChannelHandlerContext ctx, FullHttpRequest message, EndpointEntity endpoint,
                               Map<String, Object> requestPayload, String traceId, long startedNanos) throws Exception {
        ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.HTTP, endpoint,
                endpointRegistry.scenesOf(endpoint.getId()), requestPayload);
        if (!resolution.hasResponse()) {
            Map<String, Object> proxied = proxy(endpoint, message);
            if (proxied != null) {
                writeSceneResponse(ctx, message, proxied);
                record(traceId, endpoint.getId(), null, requestPayload, proxied,
                        RequestLogStatusEnum.MATCHED, "proxied", startedNanos);
                return;
            }
            writeSimple(ctx, message, HttpResponseStatus.NOT_FOUND, "No matching scene");
            record(traceId, endpoint.getId(), null, requestPayload,
                    simpleResponsePayload(404, "No matching scene"), RequestLogStatusEnum.SCENE_MISS, null, startedNanos);
            return;
        }
        Long sceneId = resolution.getSceneId();
        Map<String, Object> responsePayload = resolution.getResponsePayload();
        long delayMs = FaultInjection.consumeDelay(responsePayload);
        String fault = FaultInjection.consumeFault(responsePayload);
        applyDelay(delayMs);
        if (fault != null) {
            applyFault(ctx, message, fault);
            record(traceId, endpoint.getId(), sceneId, requestPayload, responsePayload,
                    RequestLogStatusEnum.MATCHED, "fault:" + fault, startedNanos);
            return;
        }
        writeSceneResponse(ctx, message, responsePayload);
        record(traceId, endpoint.getId(), sceneId, requestPayload, responsePayload,
                RequestLogStatusEnum.MATCHED, null, startedNanos);
    }

    private Map<String, Object> route(String method, String path) {
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", method);
        route.put("path", path);
        return route;
    }

    private void record(String traceId, Long endpointId, Long sceneId,
                        Map<String, Object> requestPayload, Map<String, Object> responsePayload,
                        RequestLogStatusEnum status, String errorMessage, long startedNanos) {
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, ProtocolEnum.HTTP,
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
        if (!contentType.contains("json")) {
            return bodyText;
        }
        try {
            return JsonUtils.read(bodyText, Object.class);
        } catch (Exception e) {
            log.warn("HTTP request body declared as JSON could not be parsed: path={}, cause={}",
                    message.uri(), e.getClass().getSimpleName());
            throw new IllegalArgumentException("Request body is not valid JSON");
        }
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
        URL targetUrl = new URL(target);
        if (!isPublicHttpTarget(targetUrl)) {
            log.warn("Proxy target rejected (non-public address): endpoint={}, host={}", endpoint.getId(), targetUrl.getHost());
            return null;
        }
        RestClient.RequestBodySpec spec = proxyClient.method(HttpMethod.valueOf(request.method().name()))
                .uri(targetUrl.toURI());
        for (Map.Entry<String, String> header : request.headers()) {
            String name = header.getKey();
            if (!HttpHeaderNames.HOST.contentEqualsIgnoreCase(name)
                    && !HttpHeaderNames.CONNECTION.contentEqualsIgnoreCase(name)
                    && !HttpHeaderNames.CONTENT_LENGTH.contentEqualsIgnoreCase(name)) {
                spec.header(name, header.getValue());
            }
        }
        if (request.content().isReadable()) {
            spec.body(ByteBufUtil.getBytes(request.content()));
        }
        try {
            return spec.exchange((req, resp) -> {
                byte[] bytes = StreamUtils.copyToByteArray(resp.getBody());
                Map<String, Object> headers = new LinkedHashMap<>();
                resp.getHeaders().forEach((name, values) -> {
                    if (!values.isEmpty()) {
                        headers.put(name, values.get(0));
                    }
                });
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("status_code", resp.getStatusCode().value());
                response.put("headers", headers);
                response.put("body", new String(bytes, StandardCharsets.UTF_8));
                return response;
            });
        } catch (RestClientResponseException e) {
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("status_code", e.getStatusCode().value());
            response.put("headers", new LinkedHashMap<>());
            response.put("body", e.getResponseBodyAsString());
            return response;
        }
    }

    private static boolean isPublicHttpTarget(URL url) {
        String protocol = url.getProtocol();
        if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
            return false;
        }
        try {
            for (java.net.InetAddress address : java.net.InetAddress.getAllByName(url.getHost())) {
                if (address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                        || address.isAnyLocalAddress() || address.isMulticastAddress()) {
                    return false;
                }
            }
            return true;
        } catch (java.net.UnknownHostException e) {
            return false;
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
            ctx.writeAndFlush(responseMessage).addListener(ChannelFutureListener.CLOSE);
        }
    }

    private void applyDelay(long delayMs) {
        if (delayMs <= 0) {
            return;
        }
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
