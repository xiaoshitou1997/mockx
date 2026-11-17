package io.mockx.protocol.radius;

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

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * RADIUS 请求处理:Access/Accounting/Disconnect/CoA 走 Endpoint 路由 + Scene 裁决。
 */
public class RadiusRequestHandler {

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

    /**
     * 处理一条 UDP 报文;返回应答字节(无需应答返回 null)。
     */
    public byte[] handle(DatagramPacket datagram) {
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();
        byte[] data = new byte[datagram.getLength()];
        System.arraycopy(datagram.getData(), datagram.getOffset(), data, 0, datagram.getLength());

        RadiusPacket request;
        try {
            request = RadiusPacketCodec.decode(data);
        } catch (IllegalArgumentException e) {
            record(traceId, null, null, fallbackRequest(data), null,
                    RequestLogStatus.ERROR, e.getMessage(), startedNanos);
            return null;
        }

        Map<String, Object> requestPayload = buildRequestPayload(request);
        String codeName = RadiusConstants.codeName(request.getCode());
        if (codeName == null) {
            record(traceId, null, null, requestPayload, null, RequestLogStatus.ERROR,
                    "unknown code " + request.getCode(), startedNanos);
            return null;
        }

        EndpointEntity endpoint = resolveEndpoint(codeName);
        if (endpoint == null) {
            record(traceId, null, null, requestPayload, null, RequestLogStatus.ENDPOINT_MISS,
                    null, startedNanos);
            return null;
        }

        Long sceneId = null;
        try {
            ResponseResolution resolution = responseResolver.resolve(Protocol.RADIUS, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), requestPayload);
            if (!resolution.hasResponse()) {
                record(traceId, endpoint.getId(), null, requestPayload, null,
                        RequestLogStatus.SCENE_MISS, null, startedNanos);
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
                        RequestLogStatus.MATCHED, ProtocolConstants.FAULT_PREFIX + fault, startedNanos);
                return null;
            }
            byte[] response = buildResponse(request, responsePayload);
            record(traceId, endpoint.getId(), sceneId, requestPayload, responsePayload,
                    RequestLogStatus.MATCHED, null, startedNanos);
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            record(traceId, endpoint.getId(), sceneId, requestPayload, null,
                    RequestLogStatus.ERROR, e.getMessage(), startedNanos);
            return null;
        } catch (Exception e) {
            record(traceId, endpoint.getId(), sceneId, requestPayload, null,
                    RequestLogStatus.ERROR, e.getMessage(), startedNanos);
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
            int named = RadiusConstants.codeValue(String.valueOf(configured));
            if (named > 0) {
                return named;
            }
            try {
                return Integer.parseInt(String.valueOf(configured));
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        // 默认配对
        if (request.getCode() == RadiusConstants.ACCESS_REQUEST) {
            return RadiusConstants.ACCESS_ACCEPT;
        }
        if (request.getCode() == RadiusConstants.ACCOUNTING_REQUEST) {
            return RadiusConstants.ACCOUNTING_RESPONSE;
        }
        if (request.getCode() == RadiusConstants.DISCONNECT_REQUEST) {
            return RadiusConstants.DISCONNECT_ACK;
        }
        if (request.getCode() == RadiusConstants.COA_REQUEST) {
            return RadiusConstants.COA_ACK;
        }
        return RadiusConstants.ACCESS_REJECT;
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
        payload.put("code", RadiusConstants.codeName(packet.getCode()));
        payload.put("identifier", packet.getIdentifier());
        Map<String, Object> attributes = new LinkedHashMap<>();
        for (RadiusAttribute attribute : packet.getAttributes()) {
            String name = RadiusConstants.attrName(attribute.getType());
            if (attribute.getType() == RadiusConstants.ATTR_USER_PASSWORD) {
                attributes.put(name, "***");
            } else {
                attributes.put(name, attribute.valueAsString());
            }
        }
        payload.put("attributes", attributes);
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("code", RadiusConstants.codeName(packet.getCode()));
        payload.put(ProtocolConstants.ROUTE, route);
        return payload;
    }

    private Map<String, Object> fallbackRequest(byte[] data) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("raw_hex", hex(data));
        return payload;
    }

    private void record(String traceId, Long endpointId, Long sceneId, Map<String, Object> request,
                        Map<String, Object> response, RequestLogStatus status, String error, long startedNanos) {
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, Protocol.RADIUS,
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
