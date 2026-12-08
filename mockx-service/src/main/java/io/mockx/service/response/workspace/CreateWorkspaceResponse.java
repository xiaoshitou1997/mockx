package io.mockx.service.response.workspace;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 创建回执：仅回显系统生成且业务闭环需要的 id（判据=用户不知道且闭环需要；客户端提交与可推断字段不回显） */
@Data
@AllArgsConstructor
public class CreateWorkspaceResponse {
    private Long id;
}
