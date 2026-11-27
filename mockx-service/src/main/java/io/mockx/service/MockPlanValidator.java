package io.mockx.service;

import io.mockx.dto.endpoint.EndpointView;
import io.mockx.dto.llm.MockPlan;
import io.mockx.dto.llm.MockPlanEndpoint;
import io.mockx.dto.llm.MockPlanScene;
import io.mockx.dto.llm.MockPlanSceneValidation;
import io.mockx.dto.llm.MockPlanValidation;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerStatus;
import io.mockx.util.JsonUtils;
import io.mockx.util.MatchUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import org.eclipse.californium.core.CoapClient;
import org.eclipse.californium.core.CoapResponse;
import org.eclipse.californium.core.coap.MediaTypeRegistry;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class MockPlanValidator {
    private static final String NOT_RUN = "NOT_RUN";
    private static final String PASSED = "PASSED";
    private static final String FAILED = "FAILED";
    private final RestClient restClient;
    private final EndpointService endpointService;

    public MockPlanValidator(RestClient.Builder restClientBuilder, EndpointService endpointService) {
        this.restClient = restClientBuilder.build();
        this.endpointService = endpointService;
    }

    public MockPlanValidation validate(ServerEntity server, Long endpointId, MockPlan plan) {
        if (server.getStatus() != ServerStatus.RUNNING) return new MockPlanValidation(NOT_RUN, Collections.<MockPlanSceneValidation>emptyList());
        List<MockPlanSceneValidation> results = new ArrayList<>();
        EndpointView scopedEndpoint = endpointId == null ? null : endpointService.get(endpointId);
        for (MockPlanEndpoint endpoint : plan.getEndpoints()) {
            Map<String, Object> route = scopedEndpoint == null ? route(endpoint) : scopedEndpoint.getRoute();
            for (MockPlanScene scene : endpoint.getScenes()) {
                if (server.getProtocol() == Protocol.COAP) results.add(validateCoapScene(server, route, scene));
                else results.add(validateScene(server, String.valueOf(route.get("method")), String.valueOf(route.get("path")), scene));
            }
        }
        boolean passed = results.stream().allMatch(result -> PASSED.equals(result.getStatus()));
        return new MockPlanValidation(passed ? PASSED : FAILED, results);
    }

    private MockPlanSceneValidation validateCoapScene(ServerEntity server, Map<String, Object> route, MockPlanScene scene) {
        try {
            Map<String, Object> example = scene.getRequestExample() == null ? Collections.<String, Object>emptyMap() : scene.getRequestExample();
            String path = example.containsKey("path") ? String.valueOf(example.get("path")) : String.valueOf(route.get("path"));
            String host = "0.0.0.0".equals(server.getHost()) ? "127.0.0.1" : server.getHost();
            CoapClient client = new CoapClient("coap://" + host + ":" + server.getPort() + path);
            String method = String.valueOf(route.get("method")).toUpperCase();
            Object body = example.get("body");
            CoapResponse response;
            if ("POST".equals(method)) response = client.post(body == null ? "" : JsonUtils.write(body), MediaTypeRegistry.APPLICATION_JSON);
            else if ("PUT".equals(method)) response = client.put(body == null ? "" : JsonUtils.write(body), MediaTypeRegistry.APPLICATION_JSON);
            else if ("DELETE".equals(method)) response = client.delete();
            else response = client.get();
            if (response == null) return new MockPlanSceneValidation(path, scene.getName(), FAILED, scene.getExpectedStatus(), null, null);
            return result(path, scene, response.getCode().value, response.getResponseText());
        } catch (Exception e) {
            return new MockPlanSceneValidation(String.valueOf(route.get("path")), scene.getName(), FAILED, scene.getExpectedStatus(), null, null);
        }
    }

    private MockPlanSceneValidation validateScene(ServerEntity server, String method, String path, MockPlanScene scene) {
        try {
            Map<String, Object> example = scene.getRequestExample() == null ? Collections.<String, Object>emptyMap() : scene.getRequestExample();
            String requestPath = example.containsKey("path") ? String.valueOf(example.get("path")) : path;
            Object body = example.get("body");
            ResponseEntity<String> response = restClient.method(HttpMethod.valueOf(method))
                    .uri(URI.create(url(server, requestPath, example)))
                    .headers(headers -> {
                        headers.setContentType(MediaType.APPLICATION_JSON);
                        Object rawHeaders = example.get("headers");
                        if (rawHeaders instanceof Map) {
                            for (Map.Entry<?, ?> entry : ((Map<?, ?>) rawHeaders).entrySet()) {
                                headers.set(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
                            }
                        }
                    })
                    .body(body == null ? null : JsonUtils.write(body))
                    .retrieve()
                    .toEntity(String.class);
            return result(requestPath, scene, response.getStatusCode().value(), response.getBody());
        } catch (RestClientResponseException e) {
            // 4xx/5xx 是合法探测结果（场景可预期非 2xx），按响应体返回而非异常
            return result(path, scene, e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (Exception e) {
            return new MockPlanSceneValidation(path, scene.getName(), FAILED, scene.getExpectedStatus(), null, null);
        }
    }

    private MockPlanSceneValidation result(String path, MockPlanScene scene, int actual, String body) {
        boolean statusMatches = scene.getExpectedStatus() == null || scene.getExpectedStatus() == actual;
        Boolean bodyMatches = scene.getExpectedBodyFields() == null ? null : MatchUtils.matches(scene.getExpectedBodyFields(), parse(body));
        boolean passed = statusMatches && (bodyMatches == null || bodyMatches);
        return new MockPlanSceneValidation(path, scene.getName(), passed ? PASSED : FAILED, scene.getExpectedStatus(), actual, bodyMatches);
    }

    private Object parse(String body) {
        try {
            return JsonUtils.read(body, Object.class);
        } catch (Exception e) {
            return body;
        }
    }

    private String url(ServerEntity server, String path, Map<String, Object> example) {
        String host = "0.0.0.0".equals(server.getHost()) ? "127.0.0.1" : server.getHost();
        String scheme = Boolean.TRUE.equals(server.getTlsEnabled()) ? "https" : "http";
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(scheme + "://" + host + ":" + server.getPort() + path);
        Object query = example.get("query_params");
        if (query instanceof Map) for (Map.Entry<?, ?> entry : ((Map<?, ?>) query).entrySet()) builder.queryParam(String.valueOf(entry.getKey()), entry.getValue());
        return builder.toUriString();
    }

    private Map<String, Object> route(MockPlanEndpoint endpoint) {
        if (endpoint.getRoute() != null && !endpoint.getRoute().isEmpty()) return endpoint.getRoute();
        Map<String, Object> route = new java.util.LinkedHashMap<>();
        route.put("method", endpoint.getMethod());
        route.put("path", endpoint.getPath());
        return route;
    }
}
