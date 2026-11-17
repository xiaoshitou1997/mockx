package io.mockx.repository;

import io.mockx.entity.AttachmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AttachmentRepository extends JpaRepository<AttachmentEntity, Long> {
    List<AttachmentEntity> findByServerIdOrderByIdDesc(Long serverId);

    List<AttachmentEntity> findByMessageIdOrderByIdAsc(Long messageId);

    List<AttachmentEntity> findByUserIdOrderByIdDesc(Long userId);

    List<AttachmentEntity> findByConversationId(Long conversationId);

    void deleteByServerId(Long serverId);
}
