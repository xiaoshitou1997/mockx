package io.mockx.service.service;

import io.mockx.service.response.endpoint.GetEndpointResponse;
import io.mockx.service.response.endpoint.PageEndpointResponseItem;
import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.MockPlanEndpoint;
import io.mockx.service.response.llm.MockPlanScene;
import io.mockx.service.response.llm.MockPlanSceneValidation;
import io.mockx.service.response.llm.MockPlanValidation;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.ServerStatusEnum;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;
import org.eclipse.californium.core.CoapClient;
import org.eclipse.californium.core.CoapResponse;
import org.eclipse.californium.core.coap.MediaTypeRegistry;
import org.eclipse.californium.elements.exception.ConnectorException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.io.IOException;
import java.util.Map;

import java.util.LinkedHashMap;
import io.mockx.service.service.EndpointService;


@Service
public class MockPlanValidator {

    private static final Logger log = LoggerFactory.getLogger(MockPlanValidator.class);

    private static final String NOT_RUN = "NOT_RUN";
    private static final String PASSED = "PASSED";
    private static final String FAILED = "FAILED";

    private static final long COAP_REQUEST_TIMEOUT_MILLIS = 5_000L;

    private static final int PROBE_CONNECT_TIMEOUT_MILLIS = 2_000;

    private static final int PROBE_READ_TIMEOUT_MILLIS = 5_000;

    private final RestClient restClient;
    private final EndpointService endpointService;

    @org.springframework.beans.factory.annotation.Autowired
    public MockPlanValidator(EndpointService endpointService) {
        this(probeClientBuilder(), endpointService);
    }

    public MockPlanValidator(RestClient.Builder restClientBuilder, EndpointService endpointService) {
        this.restClient = restClientBuilder.build();
        this.endpointService = endpointService;
    }

    private static RestClient.Builder probeClientBuilder() {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(PROBE_CONNECT_TIMEOUT_MILLIS);
        factory.setReadTimeout(PROBE_READ_TIMEOUT_MILLIS);
        return RestClient.builder().requestFactory(factory);
    }

    public MockPlanValidation validate(ServerEntity server, Long endpointId, MockPlan plan) {
        if (server.getStatus() != ServerStatusEnum.RUNNING) {
            return new MockPlanValidation(NOT_RUN, Collections.<MockPlanSceneValidation>emptyList());
        }
        List<MockPlanSceneValidation> results = new ArrayList<>();
        GetEndpointResponse scopedEndpoint = endpointId == null ? null : endpointService.get(endpointId);
        for (MockPlanEndpoint endpoint : plan.getEndpoints()) {
            Map<String, Object> route = scopedEndpoint == null ? route(endpoint) : scopedEndpoint.getRoute();
            for (MockPlanScene scene : endpoint.getScenes()) {
                results.add(validateScene(server, route, scene));
            }
        }
        boolean passed = results.stream().allMatch(result -> PASSED.equals(result.getStatus()));
        return new MockPlanValidation(passed ? PASSED : FAILED, results);
    }

    private MockPlanSceneValidation validateScene(ServerEntity server, Map<String, Object> route, MockPlanScene scene) {
        if (server.getProtocol() == ProtocolEnum.COAP) {
            return validateCoapScene(server, route, scene);
        }
        return validateHttpScene(server, String.valueOf(route.get("method")), String.valueOf(route.get("path")), scene);
    }

    private MockPlanSceneValidation validateCoapScene(ServerEntity server, Map<String, Object> route, MockPlanScene scene) {
        try {
            Map<String, Object> example = example(scene);
            String path = example.containsKey("path") ? String.valueOf(example.get("path")) : String.valueOf(route.get("path"));
            CoapClient client = coapClient(server, path);
            CoapResponse response = sendCoap(client, String.valueOf(route.get("method")).toUpperCase(), example.get("body"));
            if (response == null) {
                return failed(path, scene);
            }
            return result(path, scene, response.getCode().value, response.getResponseText());
        } catch (Exception e) {
            log.warn("CoAP mock plan probe failed: scene={}, cause={}", scene.getName(), e.getClass().getSimpleName());
            return failed(String.valueOf(route.get("path")), scene);
        }
    }

    private CoapClient coapClient(ServerEntity server, String path) {
        String host = "0.0.0.0".equals(server.getHost()) ? "127.0.0.1" : server.getHost();
        CoapClient client = new CoapClient("coap://" + host + ":" + server.getPort() + path);
        client.setTimeout(COAP_REQUEST_TIMEOUT_MILLIS);
        return client;
    }

    private CoapResponse sendCoap(CoapClient client, String method, Object body)
            throws IOException, ConnectorException {
        String payload = body == null ? "" : JsonUtils.write(body);
        switch (method) {
            case "POST":
                return client.post(payload, MediaTypeRegistry.APPLICATION_JSON);
            case "PUT":
                return client.put(payload, MediaTypeRegistry.APPLICATION_JSON);
            case "DELETE":
                return client.delete();
            default:
                return client.get();
        }
    }

    private MockPlanSceneValidation validateHttpScene(ServerEntity server, String method, String path, MockPlanScene scene) {
        try {
            Map<String, Object> example = example(scene);
            String requestPath = example.containsKey("path") ? String.valueOf(example.get("path")) : path;
            ResponseEntity<String> response = restClient.method(HttpMethod.valueOf(method))
                    .uri(URI.create(url(server, requestPath, example)))
                    .headers(headers -> applyExampleHeaders(headers, example))
                    .body(example.get("body") == null ? null : JsonUtils.write(example.get("body")))
                    .retrieve()
                    .toEntity(String.class);
            return result(requestPath, scene, response.getStatusCode().value(), response.getBody());
        } catch (RestClientResponseException e) {
            return result(path, scene, e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (Exception e) {
            log.warn("HTTP mock plan probe failed: scene={}, path={}, cause={}",
                    scene.getName(), path, e.getClass().getSimpleName());
            return failed(path, scene);
        }
    }

    private void applyExampleHeaders(HttpHeaders headers, Map<String, Object> example) {
        headers.setContentType(MediaType.APPLICATION_JSON);
        Object rawHeaders = example.get("headers");
        if (!(rawHeaders instanceof Map)) {
            return;
        }
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) rawHeaders).entrySet()) {
            headers.set(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
        }
    }

    private Map<String, Object> example(MockPlanScene scene) {
        return scene.getRequestExample() == null ? Collections.<String, Object>emptyMap() : scene.getRequestExample();
    }

    private MockPlanSceneValidation failed(String path, MockPlanScene scene) {
        return new MockPlanSceneValidation(path, scene.getName(), FAILED, scene.getExpectedStatus(), null, null);
    }

    private MockPlanSceneValidation result(String path, MockPlanScene scene, int actual, String body) {
        boolean statusMatches = scene.getExpectedStatus() == null || scene.getExpectedStatus() == actual;
        Boolean bodyMatches = scene.getExpectedBodyFields() == null ? null : matchesExpectedFields(scene, body);
        boolean passed = statusMatches && (bodyMatches == null || bodyMatches);
        return new MockPlanSceneValidation(path, scene.getName(), passed ? PASSED : FAILED, scene.getExpectedStatus(), actual, bodyMatches);
    }

    private Boolean matchesExpectedFields(MockPlanScene scene, String body) {
        Object parsed;
        try {
            parsed = JsonUtils.read(body, Object.class);
        } catch (Exception e) {
            log.warn("Mock plan probe response is not JSON, expected body fields cannot be compared: scene={}",
                    scene.getName());
            return Boolean.FALSE;
        }
        return MatchUtils.matches(scene.getExpectedBodyFields(), parsed);
    }

    private String url(ServerEntity server, String path, Map<String, Object> example) {
        String host = "0.0.0.0".equals(server.getHost()) ? "127.0.0.1" : server.getHost();
        String scheme = Boolean.TRUE.equals(server.getTlsEnabled()) ? "https" : "http";
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(scheme + "://" + host + ":" + server.getPort() + path);
        Object query = example.get("query_params");
        if (query instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) query).entrySet()) {
                builder.queryParam(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return builder.toUriString();
    }

    private Map<String, Object> route(MockPlanEndpoint endpoint) {
        if (endpoint.getRoute() != null && !endpoint.getRoute().isEmpty()) {
            return endpoint.getRoute();
        }
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", endpoint.getMethod());
        route.put("path", endpoint.getPath());
        return route;
    }
}
