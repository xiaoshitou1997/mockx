package io.mockx.service.request.user;

import io.mockx.common.web.PageReq;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "用户列表分页查询条件载体")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageUsersReq extends PageReq {

        @Schema(description = "按账号状态过滤，取值 ENABLED/DISABLED，选填")
        private UserStatusEnum status;

        @Schema(description = "关键字，匹配用户名或姓名，选填")
        private String keyword;

}
