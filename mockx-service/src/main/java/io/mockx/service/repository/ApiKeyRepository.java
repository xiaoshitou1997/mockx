package io.mockx.service.repository;

import io.mockx.service.entity.ApiKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;


public interface ApiKeyRepository extends JpaRepository<ApiKeyEntity, Long> {

    int MAX_API_KEY_ROWS = 100;

    Optional<ApiKeyEntity> findByKeyHash(String keyHash);

    List<ApiKeyEntity> findByUserId(Long userId);

    org.springframework.data.domain.Page<ApiKeyEntity> findByUserIdOrderByIdDesc(Long userId, org.springframework.data.domain.Pageable pageable);

    List<ApiKeyEntity> findTop100ByUserId(Long userId);

    boolean existsByUserIdAndActiveTrueAndName(Long userId, String name);

    boolean existsByUserIdAndActiveTrueAndNameAndIdNot(Long userId, String name, Long id);

    /** 最近使用落库（60s 节流后异步调用）；返回 0 行说明 key 已被物理删除 */
    @Modifying
    @Query("update ApiKeyEntity a set a.lastUsedAt = :at where a.id = :id")
    int touchLastUsed(@Param("id") Long id, @Param("at") Instant at);
}
