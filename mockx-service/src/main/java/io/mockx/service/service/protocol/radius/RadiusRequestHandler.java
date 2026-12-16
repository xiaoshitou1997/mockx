package io.mockx.service.service.protocol.radius;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.DatagramPacket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import io.mockx.service.service.protocol.radius.RadiusAttribute;
import io.mockx.service.service.protocol.radius.RadiusAttributes;
import io.mockx.service.service.protocol.radius.RadiusPacket;
import io.mockx.service.service.protocol.radius.RadiusPacketCodec;
import io.mockx.service.service.protocol.radius.RadiusProtocol;


public class RadiusRequestHandler {

    private static final Logger log = LoggerFactory.getLogger(RadiusRequestHandler.class);

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final String sharedSecret;

    public RadiusRequestHandler(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                EndpointResponseResolver responseResolver, String sharedSecret) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.sharedSecret = sharedSecret;
    }

    public byte[] handleRequest(DatagramPacket datagram) {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            return tracedHandle(datagram);
        } finally {
            RequestContext.clear();
        }
    }

    public byte[] tracedHandle(DatagramPacket datagram) {
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();
        byte[] data = new byte[datagram.getLength()];
        System.arraycopy(datagram.getData(), datagram.getOffset(), data, 0, datagram.getLength());

        RadiusPacket request;
        try {
            request = RadiusPacketCodec.decode(data);
        } catch (IllegalArgumentException e) {
            record(traceId, null, null, fallbackRequest(data), null,
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
            return null;
        }

        Map<String, Object> requestPayload = buildRequestPayload(request);
        String codeName = RadiusProtocol.codeName(request.getCode());
        if (codeName == null) {
            record(traceId, null, null, requestPayload, null, RequestLogStatusEnum.ERROR,
                    "unknown code " + request.getCode(), startedNanos);
            return null;
        }

        EndpointEntity endpoint = resolveEndpoint(codeName);
        if (endpoint == null) {
            record(traceId, null, null, requestPayload, null, RequestLogStatusEnum.ENDPOINT_MISS,
                    null, startedNanos);
            return null;
        }

        Long sceneId = null;
        try {
            ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.RADIUS, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), requestPayload);
            if (!resolution.hasResponse()) {
                record(traceId, endpoint.getId(), null, requestPayload, null,
                        RequestLogStatusEnum.SCENE_MISS, null, startedNanos);
                return null;
            }
            sceneId = resolution.getSceneId();
            Map<String, Object> responsePayload = resolution.getResponsePayload();
            long delayMs = FaultInjection.consumeDelay(responsePayload);
            String fault = FaultInjection.consumeFault(responsePayload);
            if (delayMs > 0) {
                Thread.sleep(delayMs);
            }
            if (fault != null) {
                record(traceId, endpoint.getId(), sceneId, requestPayload, responsePayload,
                        RequestLogStatusEnum.MATCHED, RequestLogEvent.FAULT_PREFIX + fault, startedNanos);
                return null;
            }
            byte[] response = buildResponse(request, responsePayload);
            record(traceId, endpoint.getId(), sceneId, requestPayload, responsePayload,
                    RequestLogStatusEnum.MATCHED, null, startedNanos);
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            record(traceId, endpoint.getId(), sceneId, requestPayload, null,
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
            return null;
        } catch (Exception e) {
            log.error("RADIUS request handling failed: traceId={}, code={}", traceId, request.getCode(), e);
            record(traceId, endpoint.getId(), sceneId, requestPayload, null,
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
            return null;
        }
    }

    private byte[] buildResponse(RadiusPacket request, Map<String, Object> payload) {
        int code = resolveResponseCode(request, payload);
        RadiusPacket response = new RadiusPacket();
        response.setCode(code);
        response.setIdentifier(request.getIdentifier());
        response.setAttributes(RadiusAttributes.fromPayload(payload));
        return RadiusPacketCodec.encodeResponse(response, request.getAuthenticator(), sharedSecret);
    }

    private int resolveResponseCode(RadiusPacket request, Map<String, Object> payload) {
        Object configured = payload.get("code");
        if (configured instanceof Number) {
            return ((Number) configured).intValue();
        }
        if (configured instanceof String) {
            return parseConfiguredCode(String.valueOf(configured));
        }
        return defaultResponseCode(request);
    }

    private int parseConfiguredCode(String configured) {
        int named = RadiusProtocol.codeValue(configured);
        if (named > 0) {
            return named;
        }
        try {
            return Integer.parseInt(configured);
        } catch (NumberFormatException e) {
            log.warn("RADIUS response code could not be parsed: code={}", configured);
            throw new IllegalArgumentException("RADIUS response code could not be parsed: " + configured, e);
        }
    }

    private int defaultResponseCode(RadiusPacket request) {
        if (request.getCode() == RadiusProtocol.ACCESS_REQUEST) {
            return RadiusProtocol.ACCESS_ACCEPT;
        }
        if (request.getCode() == RadiusProtocol.ACCOUNTING_REQUEST) {
            return RadiusProtocol.ACCOUNTING_RESPONSE;
        }
        if (request.getCode() == RadiusProtocol.DISCONNECT_REQUEST) {
            return RadiusProtocol.DISCONNECT_ACK;
        }
        if (request.getCode() == RadiusProtocol.COA_REQUEST) {
            return RadiusProtocol.COA_ACK;
        }
        return RadiusProtocol.ACCESS_REJECT;
    }

    private EndpointEntity resolveEndpoint(String codeName) {
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            Map<String, Object> route = endpoint.getRoute();
            if (route != null && codeName.equalsIgnoreCase(String.valueOf(route.get("code")))) {
                return endpoint;
            }
        }
        return null;
    }

    private Map<String, Object> buildRequestPayload(RadiusPacket packet) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("code", RadiusProtocol.codeName(packet.getCode()));
        payload.put("identifier", packet.getIdentifier());
        Map<String, Object> attributes = new LinkedHashMap<>();
        for (RadiusAttribute attribute : packet.getAttributes()) {
            String name = RadiusProtocol.attrName(attribute.getType());
            if (attribute.getType() == RadiusProtocol.ATTR_USER_PASSWORD) {
                attributes.put(name, "***");
            } else {
                attributes.put(name, attribute.valueAsString());
            }
        }
        payload.put("attributes", attributes);
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("code", RadiusProtocol.codeName(packet.getCode()));
        payload.put(RequestLogEvent.ROUTE, route);
        return payload;
    }

    private Map<String, Object> fallbackRequest(byte[] data) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("raw_hex", hex(data));
        return payload;
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request,
                        Map<String, Object> response, RequestLogStatusEnum status, String error, long startedNanos) {
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, ProtocolEnum.RADIUS,
                request, response, status, error,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
