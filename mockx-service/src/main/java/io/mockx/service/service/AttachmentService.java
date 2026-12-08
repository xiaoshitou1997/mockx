package io.mockx.service.service;

import io.mockx.service.response.llm.UploadAttachmentResponse;
import io.mockx.service.response.llm.ListUserAttachmentResponse;
import io.mockx.service.response.llm.ListAttachmentResponse;
import io.mockx.service.response.llm.CreateAttachmentResponse;
import io.mockx.service.response.llm.ListAttachmentResponseItem;
import io.mockx.service.request.llm.CreateAttachmentRequest;
import io.mockx.service.response.llm.ListUserAttachmentResponseItem;
import io.mockx.service.entity.AttachmentEntity;
import io.mockx.service.enums.AttachmentParseStatusEnum;
import io.mockx.common.error.Asserts;
import io.mockx.common.error.ServiceException;
import io.mockx.service.repository.AttachmentRepository;
import io.mockx.service.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import io.mockx.service.exception.AttachmentErrorCodeEnum;
import io.mockx.service.integration.oss.OssClient;
import io.mockx.service.service.AttachmentContent;
import io.mockx.service.service.AttachmentParserService;

import io.mockx.service.service.AttachmentTxService;
import io.mockx.service.service.AttachmentUploadRequest;
import io.mockx.service.service.ServerService;

@Service
public class AttachmentService {

    private static final Logger log = LoggerFactory.getLogger(AttachmentService.class);

    private static final long MAX_UPLOAD_BYTES = 20L * 1024 * 1024;

    private static final String DEFAULT_FILE_NAME = "document";

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private static final String OBJECT_KEY_PREFIX = "mockx/";

    private final AttachmentRepository attachmentRepository;
    private final ServerService serverService;
    private final OssClient ossClient;
    private final AttachmentParserService attachmentParserService;
    private final AttachmentTxService attachmentTxService;

    public AttachmentService(AttachmentRepository attachmentRepository,
                             ServerService serverService,
                             OssClient ossClient,
                             AttachmentParserService attachmentParserService,
                             AttachmentTxService attachmentTxService) {
        this.attachmentRepository = attachmentRepository;
        this.serverService = serverService;
        this.ossClient = ossClient;
        this.attachmentParserService = attachmentParserService;
        this.attachmentTxService = attachmentTxService;
    }

    @Transactional
    public CreateAttachmentResponse createAttachment(Long serverId, CreateAttachmentRequest request) {
        serverService.getWritableOrThrow(serverId);
        AttachmentEntity entity = new AttachmentEntity();
        entity.setUserId(SecurityUtils.currentUserId());
        entity.setServerId(serverId);
        entity.setName(request.getName());
        entity.setObjectKey(objectKey(serverId, request.getName()));
        entity.setContentType(request.getContentType());
        entity.setSizeBytes(request.getSizeBytes());
        AttachmentEntity saved = attachmentRepository.save(entity);
        return new CreateAttachmentResponse(saved.getId(), saved.getServerId(), saved.getName(), saved.getObjectKey(), saved.getContentType(), saved.getSizeBytes());
    }

    public UploadAttachmentResponse uploadAttachment(Long serverId, MultipartFile file) {
        serverService.getWritableOrThrow(serverId);
        AttachmentEntity saved = upload(new AttachmentUploadRequest(serverId, null, null, List.of(file)));
        return new UploadAttachmentResponse(saved.getId(), saved.getServerId(), saved.getName(), saved.getObjectKey(), saved.getContentType(), saved.getSizeBytes());
    }

    public List<ListAttachmentResponseItem> uploadConversationAttachments(AttachmentUploadRequest request) {
        serverService.getWritableOrThrow(request.serverId());
        return request.files().stream()
                .map(file -> upload(new AttachmentUploadRequest(request.serverId(), request.conversationId(),
                        request.messageId(), List.of(file))))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<ListAttachmentResponseItem> uploadConversationAttachments(Long serverId, Long conversationId, Long messageId,
                                                              List<MultipartFile> files) {
        return uploadConversationAttachments(new AttachmentUploadRequest(serverId, conversationId, messageId, files));
    }

    private AttachmentEntity upload(AttachmentUploadRequest request) {
        MultipartFile file = request.files().get(0);
        Asserts.isTrue(file != null && !file.isEmpty() && file.getSize() <= MAX_UPLOAD_BYTES,
                AttachmentErrorCodeEnum.ATTACHMENT_SIZE_LIMIT);
        String name = file.getOriginalFilename() == null ? DEFAULT_FILE_NAME : file.getOriginalFilename();
        String contentType = file.getContentType() == null ? DEFAULT_CONTENT_TYPE : file.getContentType();
        String objectKey = objectKey(request.serverId(), name);
        boolean uploaded = false;
        try {
            byte[] bytes = file.getBytes();
            attachmentParserService.detect(contentType, name, bytes);
            ossClient.put(objectKey, contentType, bytes);
            uploaded = true;
            return attachmentTxService.saveAttachment(
                    newAttachment(request, name, contentType, objectKey, bytes));
        } catch (ServiceException e) {
            if (uploaded) {
                ossClient.remove(objectKey);
            }
            throw e;
        } catch (Exception e) {
            if (uploaded) {
                ossClient.remove(objectKey);
            }
            log.error("Attachment upload failed: name={}, objectKey={}", name, objectKey, e);
            throw new ServiceException(AttachmentErrorCodeEnum.ATTACHMENT_UPLOAD_FAILED, objectKey);
        }
    }

    private AttachmentEntity newAttachment(AttachmentUploadRequest request, String name, String contentType,
                                            String objectKey, byte[] bytes) {
        AttachmentEntity entity = new AttachmentEntity();
        entity.setUserId(SecurityUtils.currentUserId());
        entity.setServerId(request.serverId());
        entity.setConversationId(request.conversationId());
        entity.setMessageId(request.messageId());
        entity.setName(name);
        entity.setObjectKey(objectKey);
        entity.setContentType(contentType);
        entity.setSizeBytes((long) bytes.length);
        entity.setParseStatus(AttachmentParseStatusEnum.PARSING);
        entity.setParsedText(attachmentParserService.parse(contentType, name, bytes));
        entity.setParseStatus(AttachmentParseStatusEnum.READY);
        return entity;
    }

    private String objectKey(Long serverId, String name) {
        String sanitized = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return OBJECT_KEY_PREFIX + SecurityUtils.currentUserId() + "/" + serverId + "/" + UUID.randomUUID() + "-" + sanitized;
    }

    @Transactional(readOnly = true)
    public ListAttachmentResponse listAttachments(Long serverId) {
        serverService.getOrThrow(serverId);
        Long userId = SecurityUtils.currentUserId();
        return new ListAttachmentResponse(attachmentRepository.findTop200ByServerIdAndUserIdOrderByIdDesc(serverId, userId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList()));
    }

    @Transactional(readOnly = true)
    public ListUserAttachmentResponse listUserAttachments() {
        List<AttachmentEntity> attachments = attachmentRepository.findTop200ByUserIdOrderByIdDesc(SecurityUtils.currentUserId());
        Set<Long> serverIds = attachments.stream().map(AttachmentEntity::getServerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> serverNames = serverService.resolveNamesByIds(serverIds);
        return new ListUserAttachmentResponse(attachments.stream()
                .map(attachment -> new ListUserAttachmentResponseItem(attachment.getId(), attachment.getServerId(),
                        serverNames.get(attachment.getServerId()), attachment.getName(),
                        attachment.getContentType(), attachment.getSizeBytes(), attachment.getParseStatus(),
                        attachment.getCreatedAt(), attachment.getUpdatedAt()))
                .collect(Collectors.toList()));
    }

    public byte[] readOriginalBytes(AttachmentEntity attachment) {
        return ossClient.get(attachment.getObjectKey());
    }

    public AttachmentContent getCurrentUserAttachmentContent(Long id) {
        AttachmentEntity attachment = getCurrentUserAttachment(id);
        return new AttachmentContent(attachment.getId(), attachment.getName(),
                attachment.getContentType(), readOriginalBytes(attachment));
    }

    public void deleteConversationAttachments(Long conversationId) {
        List<AttachmentEntity> attachments = attachmentRepository.findByConversationId(conversationId);
        attachmentTxService.deleteByIds(attachments);
        List<String> objectKeys = attachments.stream().map(AttachmentEntity::getObjectKey).toList();
        afterCommit(() -> objectKeys.forEach(ossClient::remove));
    }

    /** 服务器删除的附件清理：会话级联之后的剩余附件（服务器直传件），行删 + S3 对象 afterCommit 移除 */
    public void deleteServerAttachments(Long serverId) {
        List<AttachmentEntity> attachments = attachmentRepository.findByServerId(serverId);
        attachmentTxService.deleteByIds(attachments);
        List<String> objectKeys = attachments.stream().map(AttachmentEntity::getObjectKey).toList();
        afterCommit(() -> objectKeys.forEach(ossClient::remove));
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    @Transactional(readOnly = true)
    public AttachmentEntity getCurrentUserAttachment(Long id) {
        AttachmentEntity attachment = Asserts.notNull(attachmentRepository.findById(id).orElse(null),
                AttachmentErrorCodeEnum.ATTACHMENT_NOT_FOUND);
        Asserts.isTrue(SecurityUtils.currentUserId().equals(attachment.getUserId()),
                AttachmentErrorCodeEnum.ATTACHMENT_FORBIDDEN);
        return attachment;
    }

    private ListAttachmentResponseItem toResponse(AttachmentEntity e) {
        return new ListAttachmentResponseItem(e.getId(), e.getServerId(), e.getName(), e.getObjectKey(), e.getContentType(), e.getSizeBytes());
    }
}
