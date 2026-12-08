package io.mockx.service.request.scene;

import io.mockx.common.web.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "Scene 列表分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageScenesRequest extends PageReq {

}
