package io.mockx.service;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public record AttachmentUploadRequest(Long serverId, Long conversationId, Long messageId,
                                     List<MultipartFile> files) {
}
