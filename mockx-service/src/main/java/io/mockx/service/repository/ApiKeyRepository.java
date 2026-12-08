package io.mockx.service.repository;

import io.mockx.service.entity.ApiKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;


public interface ApiKeyRepository extends JpaRepository<ApiKeyEntity, Long> {

    int MAX_API_KEY_ROWS = 100;

    Optional<ApiKeyEntity> findByKeyHash(String keyHash);

    List<ApiKeyEntity> findByUserId(Long userId);

    org.springframework.data.domain.Page<ApiKeyEntity> findByUserIdOrderByIdDesc(Long userId, org.springframework.data.domain.Pageable pageable);

    List<ApiKeyEntity> findTop100ByUserId(Long userId);
}
