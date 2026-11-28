package io.mockx.service;

import io.mockx.dto.llm.AttachmentView;
import io.mockx.dto.llm.CreateAttachmentRequest;
import io.mockx.dto.llm.UserAttachmentView;
import io.mockx.entity.AttachmentEntity;
import io.mockx.enums.AttachmentParseStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.AttachmentRepository;
import io.mockx.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;
import java.util.stream.Collectors;
import java.util.List;

@Service
public class AttachmentService {
    private final AttachmentRepository attachmentRepository;
    private final ServerService serverService;
    private final S3CompatibleClient s3CompatibleClient;
    private final AttachmentParserService attachmentParserService;

    public AttachmentService(AttachmentRepository attachmentRepository,
                             ServerService serverService,
                             S3CompatibleClient s3CompatibleClient,
                             AttachmentParserService attachmentParserService) {
        this.attachmentRepository = attachmentRepository;
        this.serverService = serverService;
        this.s3CompatibleClient = s3CompatibleClient;
        this.attachmentParserService = attachmentParserService;
    }

    @Transactional
    public AttachmentView createAttachment(Long serverId, CreateAttachmentRequest request) {
        serverService.getWritableOrThrow(serverId);
        AttachmentEntity entity = new AttachmentEntity();
        entity.setUserId(SecurityUtils.currentUserId());
        entity.setServerId(serverId);
        entity.setName(request.getName());
        entity.setObjectKey(request.getObjectKey());
        entity.setContentType(request.getContentType());
        entity.setSizeBytes(request.getSizeBytes());
        return toView(attachmentRepository.save(entity));
    }

    @Transactional
    public AttachmentView uploadAttachment(Long serverId, MultipartFile file) {
        serverService.getWritableOrThrow(serverId);
        return upload(serverId, null, null, file);
    }

    /**
     * 逐文件独立事务上传：S3 put/remove 是网络 IO，不放在共享事务里长时间占用
     * 数据库连接（规范条款27：事务内不做网络 IO）；单文件失败不影响其他文件。
     */
    public List<AttachmentView> uploadConversationAttachments(Long serverId, Long conversationId, Long messageId,
                                                              List<MultipartFile> files) {
        serverService.getWritableOrThrow(serverId);
        return files.stream().map(file -> uploadOne(serverId, conversationId, messageId, file)).collect(Collectors.toList());
    }

    @Transactional
    protected AttachmentView uploadOne(Long serverId, Long conversationId, Long messageId, MultipartFile file) {
        return upload(serverId, conversationId, messageId, file);
    }

    private AttachmentView upload(Long serverId, Long conversationId, Long messageId, MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > 20L * 1024 * 1024)
            throw new ServiceException(MockxErrorCodeEnum.ATTACHMENT_SIZE_LIMIT);
        String name = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();
        if (!isSupportedAttachment(contentType, name))
            throw new ServiceException(MockxErrorCodeEnum.ATTACHMENT_UNSUPPORTED);
        String objectKey = "mockx/" + SecurityUtils.currentUserId() + "/" + serverId + "/" + UUID.randomUUID() + "-" + name.replaceAll("[^A-Za-z0-9._-]", "_");
        boolean uploaded = false;
        try {
            byte[] bytes = file.getBytes();
            s3CompatibleClient.put(objectKey, contentType, bytes);
            uploaded = true;
            AttachmentEntity entity = new AttachmentEntity();
            entity.setUserId(SecurityUtils.currentUserId());
            entity.setServerId(serverId);
            entity.setConversationId(conversationId);
            entity.setMessageId(messageId);
            entity.setName(name);
            entity.setObjectKey(objectKey);
            entity.setContentType(contentType);
            entity.setSizeBytes((long) bytes.length);
            entity.setParseStatus(AttachmentParseStatus.PARSING);
            entity.setParsedText(attachmentParserService.parse(contentType, name, bytes));
            entity.setParseStatus(AttachmentParseStatus.READY);
            return toView(attachmentRepository.save(entity));
        } catch (Exception e) {
            if (uploaded) s3CompatibleClient.remove(objectKey);
            throw new ServiceException(MockxErrorCodeEnum.ATTACHMENT_PARSE_FAILED, e.getMessage());
        }
    }

    private boolean isSupportedAttachment(String contentType, String name) {
        String type = contentType.toLowerCase();
        String lowerName = name.toLowerCase();
        return type.startsWith("text/") || type.startsWith("image/") || type.contains("pdf")
                || lowerName.matches(".*\\.(txt|md|csv|json|ya?ml|xml|log|png|jpe?g|webp|pdf|docx?|xlsx|pptx)$");
    }

    public List<AttachmentView> listAttachments(Long serverId) {
        serverService.getOrThrow(serverId);
        Long userId = SecurityUtils.currentUserId();
        return attachmentRepository.findByServerIdOrderByIdDesc(serverId).stream().filter(d -> userId.equals(d.getUserId())).map(this::toView).collect(Collectors.toList());
    }

    public List<UserAttachmentView> listUserAttachments() {
        return attachmentRepository.findByUserIdOrderByIdDesc(SecurityUtils.currentUserId()).stream()
                .map(attachment -> new UserAttachmentView(attachment.getId(), attachment.getServerId(),
                        serverService.getOrThrow(attachment.getServerId()).getName(), attachment.getName(),
                        attachment.getContentType(), attachment.getSizeBytes(), attachment.getParseStatus(),
                        attachment.getCreatedAt(), attachment.getUpdatedAt()))
                .collect(Collectors.toList());
    }

    public byte[] readOriginalBytes(AttachmentEntity attachment) {
        return s3CompatibleClient.get(attachment.getObjectKey());
    }

    /** 下载内容载体：不向 Controller 泄露持久层 Entity（规范条款6）。 */
    public record AttachmentContent(Long id, String name, String contentType, byte[] bytes) {
    }

    /** 归属校验 + 读取内容一步完成，Controller 只拿载体。 */
    public AttachmentContent currentUserAttachmentContent(Long id) {
        AttachmentEntity attachment = currentUserAttachment(id);
        return new AttachmentContent(attachment.getId(), attachment.getName(),
                attachment.getContentType(), readOriginalBytes(attachment));
    }

    @Transactional
    public void deleteConversationAttachments(Long conversationId) {
        List<AttachmentEntity> attachments = attachmentRepository.findByConversationId(conversationId);
        attachments.forEach(attachment -> s3CompatibleClient.remove(attachment.getObjectKey()));
        attachmentRepository.deleteAll(attachments);
    }

    public AttachmentEntity currentUserAttachment(Long id) {
        AttachmentEntity attachment = attachmentRepository.findById(id)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.ATTACHMENT_NOT_FOUND));
        if (!SecurityUtils.currentUserId().equals(attachment.getUserId())) {
            throw new ServiceException(MockxErrorCodeEnum.ATTACHMENT_FORBIDDEN);
        }
        return attachment;
    }

    private AttachmentView toView(AttachmentEntity e) {
        return new AttachmentView(e.getId(), e.getServerId(), e.getName(), e.getObjectKey(), e.getContentType(), e.getSizeBytes());
    }
}
