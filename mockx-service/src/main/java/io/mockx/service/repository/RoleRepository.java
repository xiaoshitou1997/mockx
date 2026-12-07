package io.mockx.service.repository;

import io.mockx.service.entity.RoleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;


public interface RoleRepository extends JpaRepository<RoleEntity, Long> {

    int MAX_ROLE_COUNT = 200;

    @EntityGraph(attributePaths = "permissions")
    Optional<RoleEntity> findByName(String name);

    boolean existsByName(String name);

    @Override
    @EntityGraph(attributePaths = "permissions")
    Optional<RoleEntity> findById(Long id);

    @EntityGraph(attributePaths = "permissions")
    List<RoleEntity> findByOrderByIdAsc(Pageable pageable);
}
