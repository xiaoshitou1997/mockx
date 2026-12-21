package io.mockx.service.repository;

import io.mockx.service.entity.SystemSettingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;


public interface SystemSettingRepository extends JpaRepository<SystemSettingEntity, Long> {

    Optional<SystemSettingEntity> findByKey(String key);
}
