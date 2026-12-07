package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;

import io.mockx.service.request.llm.CreateAttachmentRequest;
import io.mockx.service.response.llm.CreateAttachmentResponse;
import io.mockx.service.response.llm.ListAttachmentRow;
import io.mockx.service.response.llm.ListUserAttachmentRow;
import io.mockx.service.response.llm.UploadAttachmentResponse;
import io.mockx.service.service.AttachmentService;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.security.access.prepost.PreAuthorize;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;


@RestController
public class AttachmentController {
    private final AttachmentService service;

    public AttachmentController(AttachmentService service) {
        this.service = service;
    }

    @Operation(summary = "登记服务下的附件元数据")
    @PostMapping("/api/servers/{serverId}/attachments")
    @PreAuthorize("hasAuthority('conversation:list:chat')")
    public Result<CreateAttachmentResponse> createAttachment(@PathVariable Long serverId, @Valid @RequestBody CreateAttachmentRequest request) {
        return Result.success(new CreateAttachmentResponse(service.createAttachment(serverId, request)));
    }

    @Operation(summary = "上传附件文件")
    @PostMapping(value = "/api/servers/{serverId}/attachments/upload", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('conversation:list:chat')")
    public Result<UploadAttachmentResponse> uploadAttachment(@PathVariable Long serverId, @RequestPart MultipartFile file) {
        return Result.success(new UploadAttachmentResponse(service.uploadAttachment(serverId, file)));
    }

    @Operation(summary = "查询服务下的附件列表")
    @GetMapping("/api/servers/{serverId}/attachments")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<Page<ListAttachmentRow>> listAttachments(@PathVariable Long serverId) {
        var rows = service.listAttachments(serverId);
        return Result.success(new Page<>(rows, rows.size()));
    }

    @Operation(summary = "查询当前用户的全部附件列表")
    @GetMapping("/api/attachments")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<Page<ListUserAttachmentRow>> listUserAttachments() {
        var rows = service.listUserAttachments();
        return Result.success(new Page<>(rows, rows.size()));
    }

    @Operation(summary = "下载当前用户附件的原始内容")
    @GetMapping("/api/attachments/{id}/content")
    @PreAuthorize("hasAuthority('conversation:list')")
    public ResponseEntity<byte[]> attachmentContent(@PathVariable Long id) {
        var content = service.currentUserAttachmentContent(id);
        MediaType contentType;
        try {
            contentType = MediaType.parseMediaType(content.contentType());
        } catch (Exception e) {
            contentType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(content.name(), StandardCharsets.UTF_8).build().toString())
                .body(content.bytes());
    }
}
