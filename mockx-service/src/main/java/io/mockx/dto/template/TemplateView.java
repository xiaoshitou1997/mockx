package io.mockx.dto.template;

import io.mockx.entity.TemplateEndpointEntity;
import io.mockx.entity.TemplateEntity;
import io.mockx.entity.TemplateSceneEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@AllArgsConstructor
public class TemplateView {
    private final TemplateEntity template;
    private final List<TemplateEndpointEntity> endpoints;
    private final Map<Long, List<TemplateSceneEntity>> scenesByEndpointId;
}
