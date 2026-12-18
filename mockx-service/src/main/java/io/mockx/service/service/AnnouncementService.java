package io.mockx.service.service;

import io.mockx.common.error.Asserts;
import io.mockx.common.web.PageResp;
import io.mockx.common.util.PageUtils;
import io.mockx.service.entity.AnnouncementEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.exception.AnnouncementErrorCodeEnum;
import io.mockx.service.repository.AnnouncementRepository;
import io.mockx.service.request.announcement.PageAnnouncementsReq;
import io.mockx.service.request.admin.AdminSaveAnnouncementReq;
import io.mockx.service.response.announcement.ActiveAnnouncementItem;
import io.mockx.service.response.announcement.AdminAnnouncementItem;
import io.mockx.service.response.announcement.CreateAnnouncementResp;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


/**
 * 平台公告（M2 管理台）：管理面 CRUD（每步变更落 ADMIN_* 审计事件），
 * 用户面仅暴露 enabled=true 最新列表（登录即可，/api/announcements/active）。
 */
@Service
public class AnnouncementService {

    // 用户面生效公告取 Top10（派生查询 findTop10... 写死上限）：公告是运营触达通道，滚动窗口防刷屏。

    private final AnnouncementRepository announcementRepository;
    private final AuditLogService auditLogService;

    public AnnouncementService(AnnouncementRepository announcementRepository, AuditLogService auditLogService) {
        this.announcementRepository = announcementRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public CreateAnnouncementResp create(AdminSaveAnnouncementReq request) {
        AnnouncementEntity announcement = new AnnouncementEntity();
        announcement.setTitle(StringUtils.trim(request.getTitle()));
        announcement.setContent(request.getContent());
        announcement.setEnabled(request.getEnabled());
        announcementRepository.save(announcement);
        auditLogService.recordAdmin(AuditActionEnum.ADMIN_UPSERT_ANNOUNCEMENT,
                AuditResourceTypeEnum.ANNOUNCEMENT, announcement.getId(), announcement.getTitle());
        return new CreateAnnouncementResp(announcement.getId());
    }

    @Transactional
    public void update(Long id, AdminSaveAnnouncementReq request) {
        AnnouncementEntity announcement = requireAnnouncement(id);
        announcement.setTitle(StringUtils.trim(request.getTitle()));
        announcement.setContent(request.getContent());
        announcement.setEnabled(request.getEnabled());
        announcementRepository.save(announcement);
        auditLogService.recordAdmin(AuditActionEnum.ADMIN_UPSERT_ANNOUNCEMENT,
                AuditResourceTypeEnum.ANNOUNCEMENT, announcement.getId(), announcement.getTitle());
    }

    @Transactional
    public void delete(Long id) {
        AnnouncementEntity announcement = requireAnnouncement(id);
        announcementRepository.delete(announcement);
        auditLogService.recordAdmin(AuditActionEnum.ADMIN_DELETE_ANNOUNCEMENT,
                AuditResourceTypeEnum.ANNOUNCEMENT, announcement.getId(), announcement.getTitle());
    }

    @Transactional(readOnly = true)
    public PageResp<AdminAnnouncementItem> page(PageAnnouncementsReq request) {
        Pageable pageable = PageUtils.of(request.safePageNumber(), request.safePageSize(),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<AnnouncementEntity> result = request.getEnabled() == null
                ? announcementRepository.findAll(pageable)
                : announcementRepository.findByEnabled(request.getEnabled(), pageable);
        return PageResp.of(result, announcement -> new AdminAnnouncementItem(announcement.getId(),
                announcement.getTitle(), announcement.getContent(), announcement.isEnabled(),
                announcement.getCreatedAt(), announcement.getUpdatedAt()));
    }

    @Transactional(readOnly = true)
    public List<ActiveAnnouncementItem> active() {
        return announcementRepository.findTop10ByEnabledTrueOrderByIdDesc().stream()
                .map(announcement -> new ActiveAnnouncementItem(announcement.getId(), announcement.getTitle(),
                        announcement.getContent(), announcement.getCreatedAt()))
                .toList();
    }

    private AnnouncementEntity requireAnnouncement(Long id) {
        return Asserts.notNull(announcementRepository.findById(id).orElse(null),
                AnnouncementErrorCodeEnum.ANNOUNCEMENT_NOT_FOUND);
    }
}
