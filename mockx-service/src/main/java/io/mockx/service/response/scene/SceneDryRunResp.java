package io.mockx.service.response.scene;



public record SceneDryRunResp(boolean matched, Long sceneId, String sceneName) {

    public static SceneDryRunResp miss() {
        return new SceneDryRunResp(false, null, null);
    }
}
