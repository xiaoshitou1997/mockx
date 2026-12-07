package io.mockx.service.service;



public record TemplateInstantiationRequest(Long templateId, Long workspaceId, String serverName, Integer port) {
}
