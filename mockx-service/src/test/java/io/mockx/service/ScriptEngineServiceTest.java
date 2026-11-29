package io.mockx.service;

import io.mockx.exception.MockxErrorCodeEnum;

import io.mockx.common.error.ServiceException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.mockx.service.cache.ServerCacheManager;
import io.mockx.service.cache.ServerCache;
import io.mockx.service.store.ServerStoreManager;
import io.mockx.service.store.ServerStore;

@ExtendWith(MockitoExtension.class)

class ScriptEngineServiceTest {

    @Mock ServerCacheManager serverCacheManager;
    @Mock ServerStoreManager serverStoreManager;

    private ScriptEngineService last;

    private ScriptEngineService service() {
        last = new ScriptEngineService(serverCacheManager, serverStoreManager);
        return last;
    }

    @AfterEach
    void tearDown() {
        if (last != null) last.shutdown();
    }

    @Test
    void supportedLanguagesContainsJavaScript() {
        List<String> languages = service().supportedLanguages();
        assertTrue(languages.stream().anyMatch(name -> name.toLowerCase().contains("js")));
    }

    @Test
    void executeRunsScriptAndReturnsResponseBinding() {
        Map<String, Object> result = service().execute("js", "response = {code: 200, msg: 'ok'};", "HTTP",
                new LinkedHashMap<>());
        assertEquals(200, ((Number) result.get("code")).intValue());
        assertEquals("ok", result.get("msg"));
    }

    @Test
    void executeReturnsEvalValueWhenNoResponseBinding() {
        Map<String, Object> result = service().execute("js", "({sum: 1 + 2});", "HTTP", new LinkedHashMap<>());
        assertEquals(3, ((Number) result.get("sum")).intValue());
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
        org.mockito.Mockito.when(serverCacheManager.getOrCreate(3L)).thenReturn(cache);
        org.mockito.Mockito.when(serverStoreManager.getOrCreate(3L)).thenReturn(store);

        Map<String, Object> result = service().execute("js",
                "response = {cacheOk: cache != null, storeOk: store != null};", "IOT", new LinkedHashMap<>(), 3L);

        assertEquals(true, result.get("cacheOk"));
        assertEquals(true, result.get("storeOk"));
    }

    @Test
    void executeThrowsForUnknownLanguage() {
        io.mockx.common.error.ServiceException e = assertThrows(io.mockx.common.error.ServiceException.class,
                () -> service().execute("nonexistent-lang", "x", "HTTP", new LinkedHashMap<>()));
        assertEquals(io.mockx.exception.MockxErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE, e.getErrorCode());
    }

    @Test
    void executeThrowsWhenScriptThrows() {
        io.mockx.common.error.ServiceException e = assertThrows(io.mockx.common.error.ServiceException.class,
                () -> service().execute("js", "throw new Error('boom');", "HTTP", new LinkedHashMap<>()));
        assertEquals(io.mockx.exception.MockxErrorCodeEnum.SCRIPT_EXECUTION_FAILED, e.getErrorCode());
    }

    @Test
    void executeThrowsWhenScriptTimesOut() {
        long start = System.currentTimeMillis();
        io.mockx.common.error.ServiceException e = assertThrows(io.mockx.common.error.ServiceException.class,
                () -> service().execute("js", "java.lang.Thread.sleep(100000);", "HTTP", new LinkedHashMap<>()));
        long elapsed = System.currentTimeMillis() - start;
        assertEquals(io.mockx.exception.MockxErrorCodeEnum.SCRIPT_EXECUTION_TIMEOUT, e.getErrorCode());
        assertTrue(elapsed >= 1900, "should be bounded by the 2s timeout, actual " + elapsed + "ms");
    }

    @Test
    void executeThrowsWhenResultNotAMap() {
        io.mockx.common.error.ServiceException e = assertThrows(io.mockx.common.error.ServiceException.class,
                () -> service().execute("js", "response = 'just a string';", "HTTP", new LinkedHashMap<>()));
        assertEquals(io.mockx.exception.MockxErrorCodeEnum.SCRIPT_EXECUTION_FAILED, e.getErrorCode());
    }
}