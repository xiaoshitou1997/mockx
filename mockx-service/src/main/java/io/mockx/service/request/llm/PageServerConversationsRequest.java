package io.mockx.service.request.llm;

import io.mockx.common.web.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "分页查询服务下对话列表请求载体")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageServerConversationsRequest extends PageReq {

}
