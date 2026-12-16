package io.mockx.service.repository;

import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.enums.ConversationStatusEnum;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import java.util.Optional;

import java.util.List;
import io.mockx.service.entity.ServerEntity;


public interface ConversationRepository extends JpaRepository<ConversationEntity, Long> {

    int MAX_CONVERSATION_ROWS = 200;

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ConversationEntity c where c.id = :id")
    Optional<ConversationEntity> findByIdForUpdate(@Param("id") Long id);

    List<ConversationEntity> findByServerIdOrderByIdDesc(Long serverId);

    List<ConversationEntity> findByServerId(Long serverId);

    List<ConversationEntity> findTop200ByServerIdOrderByIdDesc(Long serverId);

    List<ConversationEntity> findByEndpointIdOrderByIdDesc(Long endpointId);

    List<ConversationEntity> findTop200ByEndpointIdOrderByIdDesc(Long endpointId);

    List<ConversationEntity> findByUserIdOrderByIdDesc(Long userId);

    List<ConversationEntity> findTop200ByUserIdOrderByIdDesc(Long userId);

    Page<ConversationEntity> findByServerIdAndUserId(Long serverId, Long userId, Pageable pageable);

    Page<ConversationEntity> findByUserId(Long userId, Pageable pageable);

    @Query("select c from ConversationEntity c where c.userId = :userId "
            + "and exists (select s.id from ServerEntity s where s.id = c.serverId) "
            + "and (:status is null or c.status = :status) "
            + "and (:keyword = '' or lower(c.title) like lower(concat('%', :keyword, '%')))")
    Page<ConversationEntity> searchByUserId(@Param("userId") Long userId,
                                            @Param("keyword") String keyword,
                                            @Param("status") ConversationStatusEnum status,
                                            Pageable pageable);
}
