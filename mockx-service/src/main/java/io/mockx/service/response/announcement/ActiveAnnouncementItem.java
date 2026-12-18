package io.mockx.service.response.announcement;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;


@Schema(description = "用户面生效公告（enabled=true 最新列表项）")
public record ActiveAnnouncementItem(
        @Schema(description = "公告 ID") Long id,
        @Schema(description = "公告标题") String title,
        @Schema(description = "公告正文") String content,
        @Schema(description = "发布时间") Instant createdAt) {
}
