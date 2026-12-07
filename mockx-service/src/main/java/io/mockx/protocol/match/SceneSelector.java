package io.mockx.protocol.match;

import io.mockx.entity.SceneEntity;
import io.mockx.enums.MatchResultEnum;
import io.mockx.util.MatchUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class SceneSelector {

    private SceneSelector() {
    }

    public static SceneSelection select(List<SceneEntity> scenes, Map<String, Object> requestPayload) {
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
