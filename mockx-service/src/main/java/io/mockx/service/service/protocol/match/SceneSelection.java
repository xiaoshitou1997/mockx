package io.mockx.service.service.protocol.match;

import io.mockx.service.entity.enums.MatchResultEnum;
import io.mockx.service.entity.SceneEntity;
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
