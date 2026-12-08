package io.mockx.service.repository;

import io.mockx.service.entity.AttachmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;


public interface AttachmentRepository extends JpaRepository<AttachmentEntity, Long> {

    int MAX_ATTACHMENT_ROWS = 200;

    List<AttachmentEntity> findByServerIdOrderByIdDesc(Long serverId);

    List<AttachmentEntity> findTop200ByServerIdOrderByIdDesc(Long serverId);

    List<AttachmentEntity> findTop200ByServerIdAndUserIdOrderByIdDesc(Long serverId, Long userId);

    List<AttachmentEntity> findByMessageIdOrderByIdAsc(Long messageId);

    List<AttachmentEntity> findTop200ByMessageIdOrderByIdAsc(Long messageId);

    List<AttachmentEntity> findByUserIdOrderByIdDesc(Long userId);

    List<AttachmentEntity> findTop200ByUserIdOrderByIdDesc(Long userId);

    List<AttachmentEntity> findByConversationId(Long conversationId);

    List<AttachmentEntity> findTop200ByConversationId(Long conversationId);

    List<AttachmentEntity> findByServerId(Long serverId);

    List<AttachmentEntity> findByMessageIdInOrderByIdAsc(Collection<Long> messageIds);
}
