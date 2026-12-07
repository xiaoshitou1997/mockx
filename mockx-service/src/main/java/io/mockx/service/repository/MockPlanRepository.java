package io.mockx.service.repository;

import io.mockx.service.entity.MockPlanEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;


public interface MockPlanRepository extends JpaRepository<MockPlanEntity, Long> {

    Optional<MockPlanEntity> findFirstByConversationIdOrderByIdDesc(Long conversationId);

    void deleteByConversationId(Long conversationId);
}
