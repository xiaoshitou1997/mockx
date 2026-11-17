package io.mockx.protocol.match;

import io.mockx.entity.SceneEntity;
import io.mockx.enums.MatchResult;
import io.mockx.util.MatchUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 通用 Scene 选择器：按 priority DESC → id ASC 遍历 Endpoint 下 Scene，首个 condition 命中即返回。
 * condition 为 Map，沿用 MatchUtils 子集匹配语义。
 */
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
                return new SceneSelection(scene, MatchResult.MATCHED);
            }
        }
        return SceneSelection.miss();
    }
}
