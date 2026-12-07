package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import io.mockx.service.integration.llm.ChatCompletionMessage;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatCompletionChoice {
    private ChatCompletionMessage message;
}
