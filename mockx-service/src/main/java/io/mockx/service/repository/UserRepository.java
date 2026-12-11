package io.mockx.service.repository;

import io.mockx.service.enums.UserStatusEnum;
import io.mockx.service.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;


public interface UserRepository extends JpaRepository<UserEntity, Long> {

    int MAX_USER_ID_BATCH = 200;

    interface UserNameView {
        Long getId();

        String getName();
    }

    UserEntity findByUsername(String username);

    long countByUsername(String username);

    long countByRole(String role);

    Page<UserEntity> findByStatus(UserStatusEnum status, Pageable pageable);

    @Query("select u from UserEntity u where (:status is null or u.status = :status) "
            + "and (lower(u.username) like lower(concat('%', :keyword, '%')) "
            + "or lower(coalesce(u.name, '')) like lower(concat('%', :keyword, '%')))")
    Page<UserEntity> search(@Param("status") UserStatusEnum status,
                            @Param("keyword") String keyword,
                            Pageable pageable);

    /** 按状态分组计数（筛选 Tabs 徽标）：与 search 的关键字语义一致（username/name like）。 */
    @Query("select u.status, count(u) from UserEntity u "
            + "where lower(u.username) like lower(concat('%', :keyword, '%')) "
            + "or lower(coalesce(u.name, '')) like lower(concat('%', :keyword, '%')) group by u.status")
    List<Object[]> statsByKeyword(@Param("keyword") String keyword);

    List<UserEntity> findByIdIn(Collection<Long> ids);

    List<UserEntity> findTop200ByIdIn(Collection<Long> ids);

    @Query("select u.id as id, u.name as name from UserEntity u where u.id in :ids")
    List<UserNameView> findNamesByIds(@Param("ids") Collection<Long> ids);
}
