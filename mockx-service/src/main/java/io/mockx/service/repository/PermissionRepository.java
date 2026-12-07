package io.mockx.service.repository;

import io.mockx.service.entity.PermissionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;


public interface PermissionRepository extends JpaRepository<PermissionEntity, Long> {

    int MAX_PERMISSION_COUNT = 500;

    List<PermissionEntity> findByCodeIn(Collection<String> codes);

    List<PermissionEntity> findAllByOrderBySortOrderAscIdAsc(org.springframework.data.domain.Pageable pageable);
}
