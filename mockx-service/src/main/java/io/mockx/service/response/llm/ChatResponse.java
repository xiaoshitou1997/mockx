package io.mockx.service.response.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.llm.ListMessageRow;

@Schema(description = "发送对话消息响应载体")
@Data
@AllArgsConstructor
public class ChatResponse {
    @Schema(description = "本轮生成的助手消息")
    private ListMessageRow message;
}
