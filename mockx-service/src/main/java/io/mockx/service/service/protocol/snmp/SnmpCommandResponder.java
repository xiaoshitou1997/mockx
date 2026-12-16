package io.mockx.service.service.protocol.snmp;

import io.mockx.service.config.RequestContext;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.service.protocol.fault.FaultInjection;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.service.protocol.resolution.ResponseResolution;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.CommandResponder;
import org.snmp4j.CommandResponderEvent;
import org.snmp4j.MessageException;
import org.snmp4j.PDU;
import org.snmp4j.PDUv1;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.mp.StatusInformation;
import org.snmp4j.smi.Null;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.VariableBinding;

import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import io.mockx.service.service.protocol.snmp.SnmpTypes;

public class SnmpCommandResponder implements CommandResponder {

    private static final Logger log = LoggerFactory.getLogger(SnmpCommandResponder.class);

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;

    public SnmpCommandResponder(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink) {
        this(endpointRegistry, serverId, requestLogSink, EndpointResponseResolver.SCENE_ONLY);
    }

    public SnmpCommandResponder(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                EndpointResponseResolver responseResolver) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
    }

    @Override
    public void processPdu(CommandResponderEvent event) {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            tracedProcessPdu(event);
        } finally {
            RequestContext.clear();
        }
    }

    public void tracedProcessPdu(CommandResponderEvent event) {
        PDU message = event.getPDU();
        if (message == null) {
            return;
        }
        String pduType = pduTypeName(message.getType());
        if (pduType == null) {
            return;
        }
        boolean isTrap = "TRAP".equals(pduType);
        boolean isInform = "INFORM".equals(pduType);
        if (!isTrap && !isInform && message.size() == 0) {
            return;
        }
        boolean v1Trap = message instanceof PDUv1;
        OID requestOid;
        if (v1Trap) {
            PDUv1 v1Pdu = (PDUv1) message;
            requestOid = v1Pdu.getEnterprise();
        } else if (isTrap || isInform) {
            requestOid = snmpTrapOidOf(message);
        } else {
            requestOid = message.get(0).getOid();
        }
        if (requestOid == null) {
            return;
        }
        String community = event.getSecurityName() == null ? ""
                : new String(event.getSecurityName(), StandardCharsets.UTF_8);
        String version = versionName(event.getMessageProcessingModel());
        boolean v1 = event.getMessageProcessingModel() == SnmpConstants.version1;
        long startedNanos = System.nanoTime();
        String traceId = UUID.randomUUID().toString();

        Map<String, Object> requestPayload = new LinkedHashMap<>();
        requestPayload.put("version", version);
        requestPayload.put("community", community);
        requestPayload.put("pdu_type", pduType);
        requestPayload.put("oid", requestOid.toDottedString());
        if (isTrap || isInform) {
            Map<String, Object> varbinds = new LinkedHashMap<>();
            for (VariableBinding vb : message.toArray()) {
                varbinds.put(vb.getOid().toDottedString(), String.valueOf(vb.getVariable()));
            }
            requestPayload.put("varbinds", varbinds);
        }
        if (v1Trap) {
            PDUv1 v1Pdu = (PDUv1) message;
            requestPayload.put("generic_trap", v1Pdu.getGenericTrap());
            requestPayload.put("specific_trap", v1Pdu.getSpecificTrap());
            requestPayload.put("agent_address", String.valueOf(v1Pdu.getAgentAddress()));
        }
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("pdu_type", pduType);
        route.put("oid", requestOid.toDottedString());
        requestPayload.put("route", route);
        if (message.getType() == PDU.SET) {
            requestPayload.put("value", String.valueOf(message.get(0).getVariable()));
        }

        if (isTrap) {
            EndpointEntity endpoint = resolveEndpoint(pduType, requestOid);
            if (endpoint == null) {
                record(traceId, null, null, requestPayload, null, RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
            } else {
                record(traceId, endpoint.getId(), null, requestPayload, null, RequestLogStatusEnum.MATCHED, null, startedNanos);
            }
            event.setProcessed(true);
            return;
        }

        PDU responseMessage = new PDU();
        responseMessage.setType(PDU.RESPONSE);
        responseMessage.setRequestID(message.getRequestID());

        if ("GETBULK".equals(pduType)) {
            int maxReps = Math.min(Math.max(message.getMaxRepetitions(), 1), 10);
            List<EndpointEntity> candidates = new ArrayList<>();
            for (EndpointEntity ep : endpointRegistry.endpoints()) {
                if (ep.getRoute() == null) {
                    continue;
                }
                OID epOid = new OID(String.valueOf(ep.getRoute().get("oid")));
                if (epOid.compareTo(requestOid) > 0) {
                    candidates.add(ep);
                }
            }
            candidates.sort(Comparator.comparing(ep -> new OID(String.valueOf(ep.getRoute().get("oid")))));
            int count = 0;
            for (EndpointEntity ep : candidates) {
                if (count >= maxReps) {
                    break;
                }
                ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.SNMP, ep,
                        endpointRegistry.scenesOf(ep.getId()), requestPayload);
                OID respOid = new OID(String.valueOf(ep.getRoute().get("oid")));
                if (resolution.hasResponse()) {
                    buildSceneResponse(responseMessage, resolution.getResponsePayload(), ep, respOid, "GETNEXT");
                } else {
                    responseMessage.add(new VariableBinding(respOid, Null.endOfMibView));
                }
                count++;
            }
            if (responseMessage.size() == 0) {
                responseMessage.add(new VariableBinding(requestOid, Null.endOfMibView));
            }
            sendResponse(event, responseMessage);
            record(traceId, null, null, requestPayload, null, RequestLogStatusEnum.MATCHED, "GETBULK:" + count, startedNanos);
            return;
        }

        Long endpointId = null;
        Long sceneId = null;
        try {
            EndpointEntity endpoint = resolveEndpoint(pduType, requestOid);
            if (endpoint == null) {
                buildMissResponse(responseMessage, requestOid, pduType, v1);
                if (isInform) {
                    echoVarbinds(responseMessage, message, requestOid);
                }
                sendResponse(event, responseMessage);
                record(traceId, null, null, requestPayload, missResponsePayload(pduType),
                        RequestLogStatusEnum.ENDPOINT_MISS, null, startedNanos);
                return;
            }
            endpointId = endpoint.getId();

            ResponseResolution resolution = responseResolver.resolve(ProtocolEnum.SNMP, endpoint,
                    endpointRegistry.scenesOf(endpoint.getId()), requestPayload);
            if (!resolution.hasResponse()) {
                buildMissResponse(responseMessage, requestOid, pduType, v1);
                if (isInform) {
                    echoVarbinds(responseMessage, message, requestOid);
                }
                sendResponse(event, responseMessage);
                record(traceId, endpointId, null, requestPayload, missResponsePayload(pduType),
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
                record(traceId, endpointId, sceneId, requestPayload, responsePayload,
                        RequestLogStatusEnum.MATCHED, "fault:" + fault, startedNanos);
                return;
            }
            buildSceneResponse(responseMessage, responsePayload, endpoint, requestOid, pduType);
            if (isInform) {
                echoVarbinds(responseMessage, message, requestOid);
            }
            sendResponse(event, responseMessage);
            record(traceId, endpointId, sceneId, requestPayload, responsePayload,
                    RequestLogStatusEnum.MATCHED, null, startedNanos);
        } catch (Exception e) {
            responseMessage.setErrorStatus(PDU.genErr);
            responseMessage.add(new VariableBinding(requestOid));
            sendResponse(event, responseMessage);
            record(traceId, endpointId, sceneId, requestPayload, errorResponsePayload(),
                    RequestLogStatusEnum.ERROR, e.getMessage(), startedNanos);
        }
    }

    private void record(String traceId, Long endpointId, Long sceneId,
                        Map<String, Object> requestPayload, Map<String, Object> responsePayload,
                        RequestLogStatusEnum status, String errorMessage, long startedNanos) {
        requestLogSink.record(new RequestLogEvent(traceId, serverId, endpointId, sceneId, ProtocolEnum.SNMP,
                requestPayload, responsePayload, status, errorMessage,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)));
    }

    private Map<String, Object> missResponsePayload(String pduType) {
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("error_status", "GETNEXT".equals(pduType) || "GETBULK".equals(pduType) ? "endOfMibView" : "noSuchObject");
        return responsePayload;
    }

    private Map<String, Object> errorResponsePayload() {
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("error_status", "genErr");
        return responsePayload;
    }

    private void sendResponse(CommandResponderEvent event, PDU responseMessage) {
        try {
            event.getMessageDispatcher().returnResponsePdu(
                    event.getMessageProcessingModel(),
                    event.getSecurityModel(),
                    event.getSecurityName(),
                    event.getSecurityLevel(),
                    responseMessage,
                    event.getMaxSizeResponsePDU(),
                    event.getStateReference(),
                    new StatusInformation());
            event.setProcessed(true);
        } catch (MessageException e) {
            log.warn("Failed to send SNMP response", e);
        }
    }

    private EndpointEntity resolveEndpoint(String pduType, OID requestOid) {
        if ("GETNEXT".equals(pduType)) {
            EndpointEntity best = null;
            OID bestOid = null;
            for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
                if (!accepts(endpoint, "GETNEXT")) {
                    continue;
                }
                OID endpointOid = new OID(String.valueOf(endpoint.getRoute().get("oid")));
                if (endpointOid.compareTo(requestOid) > 0 && (bestOid == null || endpointOid.compareTo(bestOid) < 0)) {
                    best = endpoint;
                    bestOid = endpointOid;
                }
            }
            return best;
        }
        for (EndpointEntity endpoint : endpointRegistry.endpoints()) {
            if (!accepts(endpoint, pduType)) {
                continue;
            }
            OID endpointOid = new OID(String.valueOf(endpoint.getRoute().get("oid")));
            if (endpointOid.equals(requestOid)) {
                return endpoint;
            }
        }
        return null;
    }

    private boolean accepts(EndpointEntity endpoint, String pduType) {
        if (endpoint.getRoute() == null) {
            return false;
        }
        return pduType.equalsIgnoreCase(String.valueOf(endpoint.getRoute().get("pdu_type")));
    }

    private void buildSceneResponse(PDU responseMessage, Map<String, Object> responsePayload,
                                    EndpointEntity endpoint, OID requestOid, String pduType) {
        String errorStatus = responsePayload == null ? "noError"
                : String.valueOf(responsePayload.getOrDefault("error_status", "noError"));
        int status = SnmpTypes.errorStatus(errorStatus);
        OID responseOid = "GETNEXT".equals(pduType)
                ? new OID(String.valueOf(endpoint.getRoute().get("oid")))
                : requestOid;
        if (status != PDU.noError) {
            responseMessage.setErrorStatus(status);
            responseMessage.setErrorIndex(1);
            responseMessage.add(new VariableBinding(responseOid));
            return;
        }
        String type = responsePayload == null ? "string" : String.valueOf(responsePayload.get("type"));
        Object value = responsePayload == null ? null : responsePayload.get("value");
        responseMessage.add(new VariableBinding(responseOid, SnmpTypes.toVariable(type, value)));
    }

    private void buildMissResponse(PDU responseMessage, OID requestOid, String pduType, boolean v1) {
        if (v1) {
            responseMessage.setErrorStatus(PDU.noSuchName);
            responseMessage.setErrorIndex(1);
            responseMessage.add(new VariableBinding(requestOid));
        } else {
            VariableBinding vb = new VariableBinding(requestOid);
            vb.setVariable("GETNEXT".equals(pduType) ? Null.endOfMibView : Null.noSuchObject);
            responseMessage.add(vb);
        }
    }

    private static String pduTypeName(int type) {
        switch (type) {
            case PDU.GET:
                return "GET";
            case PDU.GETNEXT:
                return "GETNEXT";
            case PDU.SET:
                return "SET";
            case PDU.GETBULK:
                return "GETBULK";
            case PDU.TRAP:
            case PDU.V1TRAP:
                return "TRAP";
            case PDU.INFORM:
                return "INFORM";
            default:
                return null;
        }
    }

    private static OID snmpTrapOidOf(PDU message) {
        for (VariableBinding vb : message.toArray()) {
            if (SnmpConstants.snmpTrapOID.equals(vb.getOid()) && vb.getVariable() instanceof OID) {
                return (OID) vb.getVariable();
            }
        }
        return message.size() > 0 ? message.get(0).getOid() : null;
    }

    private static void echoVarbinds(PDU responseMessage, PDU request, OID primaryOid) {
        for (VariableBinding vb : request.toArray()) {
            if (SnmpConstants.snmpTrapOID.equals(vb.getOid())) {
                continue;
            }
            if (!vb.getOid().equals(primaryOid)) {
                responseMessage.add(new VariableBinding(vb.getOid(), vb.getVariable()));
            }
        }
    }

    private static String versionName(int mpModel) {
        if (mpModel == SnmpConstants.version1) {
            return "1";
        }
        if (mpModel == SnmpConstants.version2c) {
            return "2c";
        }
        return "3";
    }
}
