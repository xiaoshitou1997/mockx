package io.mockx.repository;

import io.mockx.entity.RoleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<RoleEntity, Long> {
    /** Hard upper bound on roles listed without pagination; roles are an admin-managed closed set. */
    int MAX_ROLE_COUNT = 200;

    Optional<RoleEntity> findByName(String name);
    boolean existsByName(String name);

    List<RoleEntity> findByOrderByIdAsc(Pageable pageable);
}
