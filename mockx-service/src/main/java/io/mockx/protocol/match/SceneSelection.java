package io.mockx.protocol.match;

import io.mockx.enums.MatchResultEnum;
import io.mockx.entity.SceneEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class SceneSelection {

    private final SceneEntity scene;
    private final MatchResultEnum result;

    public static SceneSelection miss() {
        return new SceneSelection(null, MatchResultEnum.MISS);
    }

    public boolean hasScene() {
        return scene != null;
    }
}
