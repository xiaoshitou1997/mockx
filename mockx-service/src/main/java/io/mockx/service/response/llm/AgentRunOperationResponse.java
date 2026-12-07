package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import io.mockx.service.enums.AgentRunOperationStatusEnum;


@Data
@AllArgsConstructor
@Schema(description = "Agent 运行中单次工具调用操作的响应")
public class AgentRunOperationResponse {
    @Schema(description = "操作记录主键")
    private Long id;
    @Schema(description = "操作在运行内的执行序号，从 1 开始")
    private Integer sequence;
    @Schema(description = "被调用的工具名称，如 create_endpoint、submit_mock_plan")
    private String tool;
    @Schema(description = "模型侧工具调用标识，用于回传工具结果")
    private String toolCallId;
    @Schema(description = "工具调用入参，JSON 字符串")
    private String arguments;
    @Schema(description = "操作状态，取值同 AgentRunOperationStatusEnum 枚举名：RUNNING/COMPLETED/FAILED/BLOCKED")
    private String status;
    @Schema(description = "工具执行结果，JSON 字符串，未执行时为空")
    private String result;
    @Schema(description = "操作开始时间")
    private java.time.Instant startedAt;
    @Schema(description = "操作结束时间，未结束时为空")
    private java.time.Instant completedAt;
    @Schema(description = "失败时的错误码，成功时为空")
    private String errorCode;
    @Schema(description = "失败时的错误描述，成功时为空")
    private String errorMessage;
}
