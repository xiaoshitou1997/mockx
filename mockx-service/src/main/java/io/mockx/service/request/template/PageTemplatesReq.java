package io.mockx.service.request.template;

import io.mockx.common.web.PageReq;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.TemplateScopeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "模板列表分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageTemplatesReq extends PageReq {

        @Schema(description = "关键字，模糊匹配模板名称与说明")
        private String keyword;

        @Schema(description = "按协议筛选，取值为 ProtocolEnum 枚举名")
        private ProtocolEnum protocol;

        @Schema(description = "按分类精确筛选")
        private String category;

        @Schema(description = "按可见范围筛选：SYSTEM/WORKSPACE/USER")
        private TemplateScopeEnum scope;

}
