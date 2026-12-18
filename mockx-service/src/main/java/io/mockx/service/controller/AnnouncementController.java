package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.announcement.ActiveAnnouncementItem;
import io.mockx.service.service.AnnouncementService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


/**
 * 用户面公告（M2）：登录即可拉取 enabled=true 的最新公告（/api/** 链 authenticated 守卫）。
 * 公告维护在管理面 /admin-api/announcements。
 */
@RestController
@RequestMapping("/api/announcements")
public class AnnouncementController {

    private final AnnouncementService announcementService;

    public AnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @Operation(summary = "生效中的平台公告列表（enabled=true，按最新排序，最多 10 条）")
    @GetMapping("/active")
    public Result<List<ActiveAnnouncementItem>> active() {
        return Result.success(announcementService.active());
    }
}
