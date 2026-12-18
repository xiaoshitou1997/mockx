package io.mockx.service.request.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


/**
 * 管理端公告保存载体（M2）：创建与更新共用；enabled=false 时用户面不可见。
 */
@Schema(description = "管理端公告保存请求载体（创建与更新共用）")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AdminSaveAnnouncementReq {

    @Schema(description = "公告标题，必填，最长 128 字符")
    @NotBlank(message = "公告标题不能为空")
    @Size(max = 128, message = "公告标题最长 128 个字符")
    private String title;

    @Schema(description = "公告正文，必填")
    @NotBlank(message = "公告正文不能为空")
    private String content;

    @Schema(description = "是否启用（用户面仅展示启用中的公告）")
    @NotNull(message = "启用状态不能为空")
    private Boolean enabled;
}
