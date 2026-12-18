package io.mockx.service.response.announcement;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;


@Schema(description = "管理端公告列表行")
public record AdminAnnouncementItem(
        @Schema(description = "公告 ID") Long id,
        @Schema(description = "公告标题") String title,
        @Schema(description = "公告正文") String content,
        @Schema(description = "是否启用") boolean enabled,
        @Schema(description = "创建时间") Instant createdAt,
        @Schema(description = "最近更新时间") Instant updatedAt) {
}
