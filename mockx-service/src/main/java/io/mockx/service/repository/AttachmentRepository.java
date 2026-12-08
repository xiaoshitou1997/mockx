package io.mockx.service.repository;

import io.mockx.service.entity.AttachmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;


public interface AttachmentRepository extends JpaRepository<AttachmentEntity, Long> {

    int MAX_ATTACHMENT_ROWS = 200;

    List<AttachmentEntity> findByServerIdOrderByIdDesc(Long serverId);

    List<AttachmentEntity> findByMessageIdOrderByIdAsc(Long messageId);

    List<AttachmentEntity> findByUserIdOrderByIdDesc(Long userId);

    List<AttachmentEntity> findByConversationId(Long conversationId);

    List<AttachmentEntity> findByServerId(Long serverId);

    List<AttachmentEntity> findByMessageIdInOrderByIdAsc(Collection<Long> messageIds);
}
