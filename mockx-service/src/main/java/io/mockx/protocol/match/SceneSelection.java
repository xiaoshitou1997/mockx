package io.mockx.protocol.match;

import io.mockx.enums.MatchResult;
import io.mockx.entity.SceneEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Scene 匹配结果：命中的 Scene（可能为 null）与匹配类型。
 */
@Getter
@AllArgsConstructor
public class SceneSelection {

    private final SceneEntity scene;
    private final MatchResult result;

    public static SceneSelection miss() {
        return new SceneSelection(null, MatchResult.MISS);
    }

    public boolean hasScene() {
        return scene != null;
    }
}
