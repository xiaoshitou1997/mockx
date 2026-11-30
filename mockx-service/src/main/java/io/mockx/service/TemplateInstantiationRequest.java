package io.mockx.service;

public record TemplateInstantiationRequest(Long templateId, Long workspaceId, String serverName, Integer port) {
}
