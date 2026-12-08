package io.mockx.service.request.endpoint;

import io.mockx.common.web.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "Endpoint 列表分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageEndpointsRequest extends PageReq {

}
