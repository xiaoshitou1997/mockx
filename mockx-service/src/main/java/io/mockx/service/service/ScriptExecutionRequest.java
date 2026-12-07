package io.mockx.service.service;

import java.util.Map;


public record ScriptExecutionRequest(String language, String script, String protocol,
                                     Map<String, Object> requestPayload, Long serverId) {
}
