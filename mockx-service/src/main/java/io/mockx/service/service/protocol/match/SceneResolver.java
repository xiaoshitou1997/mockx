package io.mockx.service.service.protocol.match;

import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.enums.MatchResultEnum;
import io.mockx.common.util.MatchUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import io.mockx.service.service.protocol.match.SceneSelection;


public final class SceneResolver {

    private SceneResolver() {
    }

    public static SceneSelection resolve(List<SceneEntity> scenes, Map<String, Object> requestPayload) {
        if (scenes == null) {
            return SceneSelection.miss();
        }

        List<SceneEntity> ordered = new ArrayList<>(scenes);
        ordered.sort(Comparator
                .comparingInt((SceneEntity s) -> -(s.getPriority() == null ? 0 : s.getPriority()))
                .thenComparingLong(SceneEntity::getId));

        for (SceneEntity scene : ordered) {
            if (MatchUtils.matches(scene.getCondition(), requestPayload)) {
                return new SceneSelection(scene, MatchResultEnum.MATCHED);
            }
        }
        return SceneSelection.miss();
    }
}
