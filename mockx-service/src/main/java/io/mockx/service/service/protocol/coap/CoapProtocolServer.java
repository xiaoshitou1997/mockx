package io.mockx.service.service.protocol.coap;

import io.mockx.service.config.RequestContext;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.AbstractProtocolServer;
import io.mockx.service.service.protocol.fault.FaultInjection;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.service.protocol.resolution.ResponseResolution;
import io.mockx.common.util.JsonUtils;
import org.eclipse.californium.core.CoapResource;
import org.eclipse.californium.core.CoapServer;
import org.eclipse.californium.core.coap.CoAP;
import org.eclipse.californium.core.coap.MediaTypeRegistry;
import org.eclipse.californium.core.config.CoapConfig;
import org.eclipse.californium.core.server.resources.CoapExchange;
import org.eclipse.californium.elements.config.Configuration;
import org.eclipse.californium.elements.config.UdpConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;


public class CoapProtocolServer extends AbstractProtocolServer {

    private static final Logger log = LoggerFactory.getLogger(CoapProtocolServer.class);

    static {
        CoapConfig.register();
        UdpConfig.register();
    }

    private CoapServer coapServer;
    private final ScheduledExecutorService observeScheduler = new ScheduledThreadPoolExecutor(1, r -> {
        Thread t = new Thread(r, "coap-observe-" + server.getId());
        t.setDaemon(true);
        return t;
    });

    public CoapProtocolServer(ServerEntity server) {
        super(server);
    }

    @Override
    public void start() {
        coapServer = new CoapServer(Configuration.createStandardWithoutFile(), server.getPort());
        Map<String, CoapResource> resources = new LinkedHashMap<>();
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            Object routePath = endpoint.getRoute() == null ? null : endpoint.getRoute().get("path");
            if (routePath == null) {
                continue;
            }
            addRoute(resources, String.valueOf(routePath));
        }
        coapServer.start();
    }

    @Override
    public void stop() {
        if (coapServer != null) {
            coapServer.stop();
            coapServer.destroy();
            coapServer = null;
        }
        observeScheduler.shutdownNow();
    }

    private void addRoute(Map<String, CoapResource> resources, String path) {
        String normalized = path.startsWith("/") ? path.substring(1) : path;
        String[] segments = normalized.split("/");
        CoapResource parent = null;
        StringBuilder key = new StringBuilder();
        for (String segment : segments) {
            if (segment.isEmpty()) {
                continue;
            }
            if (key.length() > 0) {
                key.append('/');
            }
            key.append(segment);
            CoapResource resource = resources.get(key.toString());
            if (resource == null) {
                resource = new RouteResource(segment, "/" + key);
                resources.put(key.toString(), resource);
                if (parent == null) {
                    coapServer.add(resource);
                } else {
                    parent.add(resource);
                }
            }
            parent = resource;
        }
    }

    private final class RouteResource extends CoapResource {
        private final String path;
        private volatile ScheduledFuture<?> observeTask;

        private RouteResource(String name, String path) {
            super(name);
            this.path = path;
            setObservable(true);
            setObserveType(CoAP.Type.NON);
        }

        @Override
        public void handleGET(CoapExchange exchange) {
            dispatch(exchange, "GET");
        }

        @Override
        public void handlePOST(CoapExchange exchange) {
            dispatch(exchange, "POST");
        }

        @Override
        public void handlePUT(CoapExchange exchange) {
            dispatch(exchange, "PUT");
        }

        @Override
        public void handleDELETE(CoapExchange exchange) {
            dispatch(exchange, "DELETE");
        }

        private void dispatch(CoapExchange exchange, String method) {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            tracedHandle(exchange, method);
        } finally {
            RequestContext.clear();
        }
    }

    private void tracedHandle(CoapExchange exchange, String method) {
            long startedNanos = System.nanoTime();
            String traceId = UUID.randomUUID().toString();
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("method", method);
            request.put("path", path);
            request.put("query_params", exchange.getRequestOptions().getUriQuery());
            request.put("route", route(method, path));
            EndpointEntity endpoint = resolve(method);
            Long endpointId = endpoint == null ? null : endpoint.getId();
            Long sceneId = null;
            try {
                request.put("body", parseBody(exchange.getRequestPayload()));
            } catch (IllegalArgumentException e) {
                exchange.respond(CoAP.ResponseCode.BAD_REQUEST);
                record(traceId, endpointId, null, request, response(400, null),
                        RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
                return;
            }
            try {
                if (endpoint == null) {
                    exchange.respond(CoAP.ResponseCode.NOT_FOUND);
                    record(traceId, null, null, request, response(404, null), RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
                    return;
                }
                ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.COAP, endpoint,
                        endpointRegistry.scenesOf(endpointId), request);
                if (!resolution.hasResponse()) {
                    exchange.respond(CoAP.ResponseCode.NOT_FOUND);
                    record(traceId, endpointId, null, request, response(404, null), RequestLogStatusEnum.SCENE_MISS, null, startedNanos);
                    return;
                }
                sceneId = resolution.getSceneId();
                Map<String, Object> payload = resolution.getResponsePayload();
                long delay = FaultInjection.consumeDelay(payload);
                String fault = FaultInjection.consumeFault(payload);
                if (delay > 0) {
                    Thread.sleep(delay);
                }
                if (fault != null) {
                    exchange.respond(CoAP.ResponseCode.INTERNAL_SERVER_ERROR);
                    record(traceId, endpointId, sceneId, request, payload, RequestLogStatusEnum.MATCHED, "fault:" + fault, startedNanos);
                    return;
                }
                exchange.respond(responseCode(payload), body(payload), MediaTypeRegistry.APPLICATION_JSON);
                scheduleObserveNotifications(payload);
                record(traceId, endpointId, sceneId, request, payload, RequestLogStatusEnum.MATCHED, null, startedNanos);
            } catch (Exception e) {
                log.error("CoAP mock request failed: path={}, traceId={}", path, traceId, e);
                exchange.respond(CoAP.ResponseCode.INTERNAL_SERVER_ERROR);
                record(traceId, endpointId, sceneId, request, response(500, null), RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
            }
        }

        private void scheduleObserveNotifications(Map<String, Object> payload) {
            Object observe = payload.get("observe");
            if (!Boolean.TRUE.equals(observe)) {
                return;
            }
            Object intervalObj = payload.get("observe_interval");
            long interval = intervalObj instanceof Number ? ((Number) intervalObj).longValue() : 5000L;
            if (observeTask != null) {
                observeTask.cancel(false);
            }
            observeTask = observeScheduler.scheduleAtFixedRate(RequestContext.wrap(this::changed), interval, interval, TimeUnit.MILLISECONDS);
        }

        private EndpointEntity resolve(String method) {
            for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
                Map<String, Object> route = endpoint.getRoute();
                if (route != null && method.equalsIgnoreCase(String.valueOf(route.get("method")))
                        && path.equals(String.valueOf(route.get("path")))) return endpoint;
            }
            return null;
        }
    }

    private Map<String, Object> route(String method, String path) {
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", method);
        route.put("path", path);
        return route;
    }

    private Object parseBody(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        try {
            return JsonUtils.read(text, Object.class);
        } catch (Exception e) {
            log.warn("CoAP request body could not be parsed as JSON: path={}, cause={}",
                    text.length() > 0 ? text : "(empty)", e.getClass().getSimpleName());
            throw new IllegalArgumentException("CoAP request body is not valid JSON");
        }
    }

    private Map<String, Object> response(int status, Object body) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status_code", status);
        payload.put("body", body);
        return payload;
    }

    private String body(Map<String, Object> payload) {
        Object body = payload == null ? null : payload.get("body");
        return body instanceof String ? (String) body : JsonUtils.write(body);
    }

    private CoAP.ResponseCode responseCode(Map<String, Object> payload) {
        int status = payload != null && payload.get("status_code") instanceof Number
                ? ((Number) payload.get("status_code")).intValue() : 205;
        if (status >= 500) {
            return CoAP.ResponseCode.INTERNAL_SERVER_ERROR;
        }
        if (status == 404) {
            return CoAP.ResponseCode.NOT_FOUND;
        }
        if (status == 400) {
            return CoAP.ResponseCode.BAD_REQUEST;
        }
        if (status == 201) {
            return CoAP.ResponseCode.CREATED;
        }
        return CoAP.ResponseCode.CONTENT;
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request,
                        Map<String, Object> response, RequestLogStatusEnum status, String error, long startedNanos) {
        requestLogSink.record(new RequestLogEvent(traceId, server.getId(), endpointId, sceneId, ProtocolEnum.COAP, request,
                response, status, error, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }
}
