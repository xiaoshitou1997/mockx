package io.mockx.repository;

import io.mockx.entity.PermissionEntity;
import io.mockx.enums.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PermissionRepository extends JpaRepository<PermissionEntity, Long> {
    List<PermissionEntity> findByCodeIn(Collection<Permission> codes);
}
