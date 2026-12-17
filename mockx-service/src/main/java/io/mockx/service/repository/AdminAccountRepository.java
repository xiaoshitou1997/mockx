package io.mockx.service.repository;

import io.mockx.service.entity.AdminAccountEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface AdminAccountRepository extends JpaRepository<AdminAccountEntity, Long> {

    AdminAccountEntity findByUsername(String username);

    boolean existsByUsername(String username);

    Page<AdminAccountEntity> findByStatus(UserStatusEnum status, Pageable pageable);

    @Query("select a from AdminAccountEntity a where (:status is null or a.status = :status) "
            + "and (lower(a.username) like lower(concat('%', :keyword, '%')) "
            + "or lower(coalesce(a.name, '')) like lower(concat('%', :keyword, '%')))")
    Page<AdminAccountEntity> search(@Param("status") UserStatusEnum status,
                                    @Param("keyword") String keyword,
                                    Pageable pageable);
}
