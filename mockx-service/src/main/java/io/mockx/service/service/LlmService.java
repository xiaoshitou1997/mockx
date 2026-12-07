package io.mockx.service.service;

import io.mockx.service.config.LlmProperties;
import io.mockx.service.response.llm.GetLlmCapabilitiesResponse;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.stereotype.Service;


@Service
public class LlmService {

    private final OpenAiChatModel chatModel;
    private final LlmProperties properties;

    public LlmService(OpenAiChatModel chatModel, LlmProperties properties) {
        this.chatModel = chatModel;
        this.properties = properties;
    }

    public GetLlmCapabilitiesResponse getCapabilities() {
        String modelId = chatModel.getDefaultOptions() == null
                ? null : chatModel.getDefaultOptions().getModel();
        return new GetLlmCapabilitiesResponse(modelId, properties.getModel().getContext());
    }
}
