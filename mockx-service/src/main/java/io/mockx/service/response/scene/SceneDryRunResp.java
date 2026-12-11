package io.mockx.service.response.scene;

/**
 * 场景试匹配结果：命中时带场景标识（按优先级降序、创建顺序评估，与运行态一致）。
 */
public record SceneDryRunResp(boolean matched, Long sceneId, String sceneName) {

    public static SceneDryRunResp miss() {
        return new SceneDryRunResp(false, null, null);
    }
}
