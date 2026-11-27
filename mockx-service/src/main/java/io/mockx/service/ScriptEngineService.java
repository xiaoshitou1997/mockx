package io.mockx.service;

import io.mockx.service.cache.ServerCache;
import io.mockx.service.cache.ServerCacheManager;
import io.mockx.service.store.ServerStore;
import io.mockx.service.store.ServerStoreManager;
import io.mockx.util.JsonUtils;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import javax.script.Bindings;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineFactory;
import javax.script.ScriptEngineManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

@Service
public class ScriptEngineService {
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final ServerCacheManager serverCacheManager;
    private final ServerStoreManager serverStoreManager;

    public ScriptEngineService(ServerCacheManager serverCacheManager, ServerStoreManager serverStoreManager) {
        this.serverCacheManager = serverCacheManager;
        this.serverStoreManager = serverStoreManager;
    }

    public List<String> supportedLanguages() {
        List<String> languages = new ArrayList<>();
        for (ScriptEngineFactory factory : new ScriptEngineManager().getEngineFactories()) {
            for (String name : factory.getNames()) if (!languages.contains(name)) languages.add(name);
        }
        Collections.sort(languages);
        return languages;
    }

    public Map<String, Object> execute(String language, String script, String protocol,
                                       Map<String, Object> requestPayload) {
        return execute(language, script, protocol, requestPayload, null);
    }

    public Map<String, Object> execute(String language, String script, String protocol,
                                       Map<String, Object> requestPayload, Long serverId) {
        try {
            Future<Map<String, Object>> task = executor.submit(() -> evaluate(language, script, protocol, requestPayload, serverId));
            return task.get(2000, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("脚本执行失败: " + e.getMessage(), e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> evaluate(String language, String script, String protocol,
                                         Map<String, Object> requestPayload, Long serverId) throws Exception {
        ScriptEngine engine = new ScriptEngineManager().getEngineByName(language);
        if (engine == null) throw new IllegalArgumentException("脚本语言不可用: " + language);
        Bindings bindings = engine.createBindings();
        bindings.put("request", requestPayload);
        bindings.put("protocol", protocol);
        if (serverId != null) {
            ServerCache cache = serverCacheManager.getOrCreate(serverId);
            bindings.put("cache", cache);
            ServerStore store = serverStoreManager.getOrCreate(serverId);
            bindings.put("store", store);
        }
        Object value = engine.eval(script, bindings);
        Object response = bindings.getOrDefault("response", value);
        Map<String, Object> result = JsonUtils.convertValue(response, Map.class);
        if (result == null) throw new IllegalArgumentException("脚本必须返回响应对象");
        return new LinkedHashMap<>(result);
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
