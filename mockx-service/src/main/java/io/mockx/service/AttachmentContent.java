package io.mockx.service;

public record AttachmentContent(Long id, String name, String contentType, byte[] bytes) {
}
