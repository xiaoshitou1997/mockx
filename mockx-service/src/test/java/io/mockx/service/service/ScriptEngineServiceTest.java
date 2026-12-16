package io.mockx.service.service;


import io.mockx.common.error.ServiceException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.protocol.cache.ServerCache;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;
import io.mockx.service.service.protocol.store.ServerStore;
import io.mockx.service.exception.ScriptErrorCodeEnum;
import io.mockx.service.service.protocol.cache.ServerCache;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.ScriptEngineService;
import io.mockx.service.service.protocol.store.ServerStore;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;

@ExtendWith(MockitoExtension.class)

class ScriptEngineServiceTest {

    @Mock ServerCacheRegistry serverCacheRegistry;
    @Mock ServerStoreRegistry serverStoreRegistry;

    private ScriptEngineService last;

    private ScriptEngineService service() {
        last = new ScriptEngineService(serverCacheRegistry, serverStoreRegistry);
        return last;
    }

    @AfterEach
    void tearDown() {
        if (last != null) last.shutdown();
    }

    @BeforeAll
    static void warmUpScriptEngine() {
        ScriptEngineService warmUp = new ScriptEngineService(null, null);
        try {
            warmUp.executeScript("js", "1;", "HTTP", new LinkedHashMap<>());
        } catch (Exception ignored) {
        } finally {
            warmUp.shutdown();
        }
    }

    @Test
    void supportedLanguagesContainsJavaScript() {
        List<String> languages = service().getSupportedLanguages().getLanguages();
        assertThat(languages.stream().anyMatch(name -> name.toLowerCase().contains("js"))).isTrue();
    }

    @Test
    void executeRunsScriptAndReturnsResponseBinding() {
        Map<String, Object> result = service().executeScript("js", "response = {code: 200, msg: 'ok'};", "HTTP",
                new LinkedHashMap<>());
        assertThat(((Number) result.get("code")).intValue()).isEqualTo(200);
        assertThat(result.get("msg")).isEqualTo("ok");
    }

    @Test
    void executeReturnsEvalValueWhenNoResponseBinding() {
        Map<String, Object> result = service().executeScript("js", "({sum: 1 + 2});", "HTTP", new LinkedHashMap<>());
        assertThat(((Number) result.get("sum")).intValue()).isEqualTo(3);
    }

    @Test
    void executeBindsCacheAndStoreWhenServerIdGiven() {
        ServerCache cache = new ServerCache() {
            @Override public Object get(String key) { return null; }
            @Override public void put(String key, Object value) { }
            @Override public void put(String key, Object value, int ttlSeconds) { }
            @Override public void remove(String key) { }
            @Override public Set<String> keys() { return Collections.emptySet(); }
            @Override public void clear() { }
        };
        ServerStore store = new ServerStore() {
            @Override public String insert(String collection, Map<String, Object> doc) { return null; }
            @Override public Map<String, Object> findById(String collection, String id) { return null; }
            @Override public List<Map<String, Object>> find(String collection, Map<String, Object> query, int limit) { return null; }
            @Override public Map<String, Object> findOne(String collection, Map<String, Object> query) { return null; }
            @Override public long count(String collection, Map<String, Object> query) { return 0; }
            @Override public boolean update(String collection, String id, Map<String, Object> patch) { return false; }
            @Override public boolean remove(String collection, String id) { return false; }
            @Override public long removeByQuery(String collection, Map<String, Object> query) { return 0; }
            @Override public List<String> collections() { return Collections.emptyList(); }
        };
        org.mockito.Mockito.when(serverCacheRegistry.getOrCreate(3L)).thenReturn(cache);
        org.mockito.Mockito.when(serverStoreRegistry.getOrCreate(3L)).thenReturn(store);

        Map<String, Object> result = service().executeScript("js",
                "response = {cacheOk: cache != null, storeOk: store != null};", "IOT", new LinkedHashMap<>(), 3L);

        assertThat(result.get("cacheOk")).isEqualTo(true);
        assertThat(result.get("storeOk")).isEqualTo(true);
    }

    @Test
    void executeThrowsForUnknownLanguage() {
        io.mockx.common.error.ServiceException e = catchThrowableOfType(() -> service().executeScript("nonexistent-lang", "x", "HTTP", new LinkedHashMap<>()), io.mockx.common.error.ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ScriptErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE);
    }

    @Test
    void executeThrowsWhenScriptThrows() {
        io.mockx.common.error.ServiceException e = catchThrowableOfType(() -> service().executeScript("js", "throw new Error('boom');", "HTTP", new LinkedHashMap<>()), io.mockx.common.error.ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ScriptErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
    }

    @Test
    void executeThrowsWhenScriptTimesOut() {
        io.mockx.common.error.ServiceException e = catchThrowableOfType(() -> service().executeScript("js", "while (true) {}", "HTTP", new LinkedHashMap<>()), io.mockx.common.error.ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ScriptErrorCodeEnum.SCRIPT_EXECUTION_TIMEOUT);
    }

    @Test
    void javaClassAccessIsDeniedByTheSandbox() {
        io.mockx.common.error.ServiceException e = catchThrowableOfType(() -> service().executeScript("js", "java.lang.Thread.sleep(1);", "HTTP", new LinkedHashMap<>()), io.mockx.common.error.ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ScriptErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
    }

    @Test
    void executeThrowsWhenResultNotAMap() {
        io.mockx.common.error.ServiceException e = catchThrowableOfType(() -> service().executeScript("js", "response = 'just a string';", "HTTP", new LinkedHashMap<>()), io.mockx.common.error.ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ScriptErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
    }
}
