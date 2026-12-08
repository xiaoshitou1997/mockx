package io.mockx.service.request.apikey;

import io.mockx.common.web.PageReq;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "API Key 分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageApiKeysRequest extends PageReq {
}
