package io.mockx.service;

import io.mockx.enums.AgentMode;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public record ChatWithAttachmentsRequest(Long conversationId, String content, List<MultipartFile> files, AgentMode mode) {
}
