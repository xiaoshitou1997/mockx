package io.mockx.service.service;

import io.mockx.service.entity.enums.AgentModeEnum;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;


public record ChatWithAttachmentsRequest(Long conversationId, String content, List<MultipartFile> files, AgentModeEnum mode) {
}
