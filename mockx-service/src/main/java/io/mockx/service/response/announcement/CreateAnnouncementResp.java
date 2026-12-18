package io.mockx.service.response.announcement;

import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "新建公告响应")
public record CreateAnnouncementResp(
        @Schema(description = "公告 ID") Long id) {
}
