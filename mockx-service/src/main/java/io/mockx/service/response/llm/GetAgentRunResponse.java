package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import io.mockx.service.enums.AgentModeEnum;
import io.mockx.service.enums.AgentRunStatusEnum;
import io.mockx.service.response.llm.AgentRunOperationResponse;


@Data
@AllArgsConstructor
@Schema(description = "一次 Agent 运行的响应，含运行状态与操作明细")
public class GetAgentRunResponse {
    @Schema(description = "Agent 运行主键")
    private Long id;
    @Schema(description = "运行状态，取值同 AgentRunStatusEnum 枚举名：RUNNING/COMPLETED/CANCELLED/FAILED")
    private String status;
    @Schema(description = "运行模式，取值同 AgentModeEnum 枚举名：PLAN/BUILD")
    private String mode;
    @Schema(description = "本次运行产出的 Mock 方案主键，未产出方案时为空")
    private Long mockPlanId;
    @Schema(description = "已完成的操作数")
    private Integer completedOperations;
    @Schema(description = "运行结果摘要，模型回复正文")
    private String summary;
    @Schema(description = "失败时的错误码，成功时为空")
    private String errorCode;
    @Schema(description = "失败时的错误描述，成功时为空")
    private String errorMessage;
    @Schema(description = "运行创建时间")
    private Instant createdAt;
    @Schema(description = "运行最近更新时间")
    private Instant updatedAt;
    @Schema(description = "本次运行内的工具调用操作列表，按执行顺序排列")
    private List<AgentRunOperationResponse> operations;
}
