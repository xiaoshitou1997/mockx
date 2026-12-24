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
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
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
    private static final int POOL_MAX = 8;

    /**
     * 脚本执行并发上限：每请求一个 one-shot 守护线程执行（脚本 while(true){} 不响应
     * Thread.interrupt，共享线程池的线程被卡死即整池瘫痪——2026-12-23 实测死循环脚本
     * 后续请求全部 500）。卡死线程有上限（信号量封顶），服务器其余功能不受影响。
     */
    private final Semaphore executionSlots = new Semaphore(POOL_MAX);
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
        if (!executionSlots.tryAcquire()) {
            throw Asserts.fail(ScriptErrorCodeEnum.SCRIPT_EXECUTION_TIMEOUT);
        }
        ExecutorService oneShot = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "script-engine");
            thread.setDaemon(true);
            return thread;
        });
        Future<Map<String, Object>> task = oneShot.submit(() -> {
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
        } finally {
            executionSlots.release();
            oneShot.shutdownNow();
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
        // one-shot 线程为 daemon 且单请求生命周期，容器关停无需逐一回收
    }
}
