package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;


@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatCompletionResponse {
    private List<ChatCompletionChoice> choices;
}
