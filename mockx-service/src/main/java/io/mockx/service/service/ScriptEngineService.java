package io.mockx.service.service;
import io.mockx.common.error.Asserts;

import io.mockx.service.response.script.GetScriptLanguagesResp;
import io.mockx.common.error.ServiceException;
import io.mockx.service.config.RequestContext;
import io.mockx.service.service.protocol.cache.ServerCache;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.protocol.store.ServerStore;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;
import io.mockx.common.util.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import io.mockx.service.exception.ScriptErrorCodeEnum;
import io.mockx.service.service.protocol.cache.ServerCache;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;

import io.mockx.service.service.ScriptExecutionRequest;
import io.mockx.service.service.protocol.store.ServerStore;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;

@Service
public class ScriptEngineService {

    private static final Logger log = LoggerFactory.getLogger(ScriptEngineService.class);

    private static final long EXECUTE_TIMEOUT_MILLIS = 2000;
    private static final int POOL_CORE = 4;
    private static final int POOL_MAX = 8;
    private static final int POOL_QUEUE = 64;

    private final ExecutorService executor = new ThreadPoolExecutor(POOL_CORE, POOL_MAX,
            60L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(POOL_QUEUE),
            runnable -> {
                Thread thread = new Thread(runnable, "script-engine");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());
    private final List<ScriptEngineFactory> engineFactories;
    private final ServerCacheRegistry serverCacheRegistry;
    private final ServerStoreRegistry serverStoreRegistry;

    public ScriptEngineService(ServerCacheRegistry serverCacheRegistry, ServerStoreRegistry serverStoreRegistry) {
        this.serverCacheRegistry = serverCacheRegistry;
        this.serverStoreRegistry = serverStoreRegistry;
        this.engineFactories = new ArrayList<>(new ScriptEngineManager().getEngineFactories());
    }

    public GetScriptLanguagesResp getSupportedLanguages() {
        List<String> languages = new ArrayList<>();
        for (ScriptEngineFactory factory : engineFactories) {
            for (String name : factory.getNames()) {
                if (!languages.contains(name)) {
                    languages.add(name);
                }
            }
        }
        Collections.sort(languages);
        return new GetScriptLanguagesResp(languages);
    }

    public Map<String, Object> executeScript(String language, String script, String protocol,
                                       Map<String, Object> requestPayload) {
        return executeScript(new ScriptExecutionRequest(language, script, protocol, requestPayload, null));
    }

    public Map<String, Object> executeScript(String language, String script, String protocol,
                                       Map<String, Object> requestPayload, Long serverId) {
        return executeScript(new ScriptExecutionRequest(language, script, protocol, requestPayload, serverId));
    }

    public Map<String, Object> executeScript(ScriptExecutionRequest request) {
        Map<String, String> context = RequestContext.capture();
        Future<Map<String, Object>> task = executor.submit(() -> {
            RequestContext.restore(context);
            try {
                return evaluate(request);
            } finally {
                RequestContext.clear();
            }
        });
        try {
            return task.get(EXECUTE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            task.cancel(true);
            throw Asserts.fail(ScriptErrorCodeEnum.SCRIPT_EXECUTION_TIMEOUT);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ServiceException biz) {
                throw biz;
            }
            log.error("Script execution failed: language={}, cause={}",
                    request.language(), e.getCause() == null ? null : e.getCause().getClass().getSimpleName());
            throw Asserts.fail(ScriptErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
        } catch (CancellationException e) {
            throw Asserts.fail(ScriptErrorCodeEnum.SCRIPT_EXECUTION_TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw Asserts.fail(ScriptErrorCodeEnum.SCRIPT_EXECUTION_INTERRUPTED);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Script execution failed: language={}, cause={}",
                    request.language(), e.getClass().getSimpleName());
            throw Asserts.fail(ScriptErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> evaluate(ScriptExecutionRequest request) throws Exception {
        ScriptEngine engine = newEngine(request.language());
        Asserts.isTrue(engine != null, ScriptErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE, request.language());
        Bindings bindings = engine.createBindings();
        bindings.put("request", request.requestPayload());
        bindings.put("protocol", request.protocol());
        if (request.serverId() != null) {
            ServerCache cache = serverCacheRegistry.getOrCreate(request.serverId());
            bindings.put("cache", cache);
            ServerStore store = serverStoreRegistry.getOrCreate(request.serverId());
            bindings.put("store", store);
        }
        Object value = engine.eval(request.script(), bindings);
        Object response = bindings.getOrDefault("response", value);
        Map<String, Object> result = JsonUtils.convertValue(response, Map.class);
        Asserts.isTrue(result != null, ScriptErrorCodeEnum.SCRIPT_RESULT_INVALID);
        return new LinkedHashMap<>(result);
    }

    private ScriptEngine newEngine(String language) {
        for (ScriptEngineFactory factory : engineFactories) {
            for (String name : factory.getNames()) {
                if (name.equalsIgnoreCase(language)) {
                    return sandboxed(factory);
                }
            }
        }
        return null;
    }

    private ScriptEngine sandboxed(ScriptEngineFactory factory) {
        if (factory instanceof org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory nashorn) {
            return nashorn.getScriptEngine(className -> false);
        }
        return factory.getScriptEngine();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
