package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.web.Result;

import io.mockx.service.request.llm.CreateAttachmentReq;
import io.mockx.service.response.llm.CreateAttachmentResp;
import io.mockx.service.response.llm.UploadAttachmentResp;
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

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;


@RestController
public class AttachmentController {
    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @Operation(summary = "登记服务下的附件元数据")
    @Audited(AuditEventEnum.ATTACHMENT_CREATE)
    @PostMapping("/api/servers/{serverId}/attachments")
    public Result<CreateAttachmentResp> createAttachment(@PathVariable Long serverId, @Valid @RequestBody CreateAttachmentReq request) {
        return Result.success(attachmentService.createAttachment(serverId, request));
    }

    @Operation(summary = "上传附件文件")
    @Audited(AuditEventEnum.ATTACHMENT_CREATE)
    @PostMapping(value = "/api/servers/{serverId}/attachments/upload", consumes = "multipart/form-data")
    public Result<UploadAttachmentResp> uploadAttachment(@PathVariable Long serverId, @RequestPart MultipartFile file) {
        return Result.success(attachmentService.uploadAttachment(serverId, file));
    }

    @Operation(summary = "下载当前用户附件的原始内容")
    @GetMapping("/api/attachments/{id}/content")
    public ResponseEntity<byte[]> getAttachmentContent(@PathVariable Long id) {
        var content = attachmentService.getCurrentUserAttachmentContent(id);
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
