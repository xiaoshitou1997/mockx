package io.mockx.protocol.model;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;

import java.util.Collections;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 单个运行中 ProtocolServer 的 Endpoint/Scene 注册表。
 * replace 时整体替换内部状态，保证请求侧看到同一批 endpoints/scenes。
 */
public final class EndpointRegistry {

    private volatile Snapshot snapshot = new Snapshot(Collections.emptyList(), Collections.emptyMap());

    public List<EndpointEntity> endpoints() {
        return snapshot.endpoints;
    }

    public List<SceneEntity> scenesOf(Long endpointId) {
        List<SceneEntity> scenes = snapshot.scenesByEndpointId.get(endpointId);
        return scenes == null ? Collections.emptyList() : scenes;
    }

    public void replace(List<EndpointEntity> endpoints, Map<Long, List<SceneEntity>> scenesByEndpointId) {
        List<EndpointEntity> endpointSnapshot = endpoints == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(endpoints));
        Map<Long, List<SceneEntity>> sceneSnapshot = new HashMap<>();
        if (scenesByEndpointId != null) {
            for (Map.Entry<Long, List<SceneEntity>> entry : scenesByEndpointId.entrySet()) {
                List<SceneEntity> scenes = entry.getValue() == null
                        ? Collections.emptyList()
                        : Collections.unmodifiableList(new ArrayList<>(entry.getValue()));
                sceneSnapshot.put(entry.getKey(), scenes);
            }
        }
        snapshot = new Snapshot(endpointSnapshot, Collections.unmodifiableMap(sceneSnapshot));
    }

    private static final class Snapshot {
        private final List<EndpointEntity> endpoints;
        private final Map<Long, List<SceneEntity>> scenesByEndpointId;

        private Snapshot(List<EndpointEntity> endpoints, Map<Long, List<SceneEntity>> scenesByEndpointId) {
            this.endpoints = endpoints;
            this.scenesByEndpointId = scenesByEndpointId;
        }
    }
}
