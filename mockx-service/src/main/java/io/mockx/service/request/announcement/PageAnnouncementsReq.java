package io.mockx.service.request.announcement;

import io.mockx.common.web.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "管理端公告分页查询条件（M2）")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageAnnouncementsReq extends PageReq {

        @Schema(description = "按启用状态过滤，为空表示全部")
        private Boolean enabled;

}
