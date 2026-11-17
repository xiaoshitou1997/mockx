package io.mockx.repository;

import io.mockx.enums.UserStatus;
import io.mockx.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    UserEntity findByUsername(String username);

    long countByUsername(String username);

    long countByRole(String role);

    Page<UserEntity> findByStatus(UserStatus status, Pageable pageable);

    /** 用户页搜索：用户名或姓名包含关键字，可叠加状态过滤（管理端全量分页，不做前端单页过滤）。 */
    @Query("select u from UserEntity u where (:status is null or u.status = :status) "
            + "and (lower(u.username) like lower(concat('%', :keyword, '%')) "
            + "or lower(coalesce(u.name, '')) like lower(concat('%', :keyword, '%')))")
    Page<UserEntity> search(@Param("status") UserStatus status,
                            @Param("keyword") String keyword,
                            Pageable pageable);

    List<UserEntity> findByIdIn(Collection<Long> ids);
}
