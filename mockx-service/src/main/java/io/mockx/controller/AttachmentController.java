package io.mockx.controller;

import io.mockx.common.web.Page;

import io.mockx.entity.AttachmentEntity;
import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.dto.llm.AttachmentView;
import io.mockx.dto.llm.CreateAttachmentRequest;
import io.mockx.dto.llm.UserAttachmentView;
import io.mockx.service.AttachmentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import jakarta.validation.Valid;
import java.util.List;
import java.nio.charset.StandardCharsets;

@RestController
public class AttachmentController {
    private final AttachmentService service;

    public AttachmentController(AttachmentService service) {
        this.service = service;
    }

    @PostMapping("/api/servers/{serverId}/attachments")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<AttachmentView> createAttachment(@PathVariable Long serverId, @Valid @RequestBody CreateAttachmentRequest request) {
        return ApiResponse.ok(service.createAttachment(serverId, request));
    }

    @PostMapping(value = "/api/servers/{serverId}/attachments/upload", consumes = "multipart/form-data")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<AttachmentView> uploadAttachment(@PathVariable Long serverId, @RequestPart MultipartFile file) {
        return ApiResponse.ok(service.uploadAttachment(serverId, file));
    }

    @GetMapping("/api/servers/{serverId}/attachments")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<Page<AttachmentView>> listAttachments(@PathVariable Long serverId) {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = service.listAttachments(serverId);
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/api/attachments")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<Page<UserAttachmentView>> listUserAttachments() {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = service.listUserAttachments();
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/api/attachments/{id}/content")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ResponseEntity<byte[]> attachmentContent(@PathVariable Long id) {
        AttachmentEntity attachment = service.currentUserAttachment(id);
        MediaType contentType;
        try {
            contentType = MediaType.parseMediaType(attachment.getContentType());
        } catch (Exception ignored) {
            contentType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.getName(), StandardCharsets.UTF_8).build().toString())
                .body(service.readOriginalBytes(attachment));
    }
}
