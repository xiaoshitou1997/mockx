package io.mockx.service.repository;

import io.mockx.service.entity.AnnouncementEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;


public interface AnnouncementRepository extends JpaRepository<AnnouncementEntity, Long> {

    Page<AnnouncementEntity> findByEnabled(Boolean enabled, Pageable pageable);

    List<AnnouncementEntity> findTop10ByEnabledTrueOrderByIdDesc();
}
