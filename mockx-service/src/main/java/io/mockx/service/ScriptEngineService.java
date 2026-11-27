package io.mockx.service;

import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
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
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Endpoint「脚本响应」执行器：脚本在独立线程池中限时执行，防止失控脚本阻塞 Mock 请求线程。
 * 池显式声明（有界队列 + Caller 饱和拒绝），超时任务强制中断；语言查询复用单例 ScriptEngineManager。
 */
@Service
public class ScriptEngineService {

    /** 单脚本执行上限；脚本用于轻量请求变换，超出即视为失控。 */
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
    private final ScriptEngineManager engineManager = new ScriptEngineManager();
    private final ServerCacheManager serverCacheManager;
    private final ServerStoreManager serverStoreManager;

    public ScriptEngineService(ServerCacheManager serverCacheManager, ServerStoreManager serverStoreManager) {
        this.serverCacheManager = serverCacheManager;
        this.serverStoreManager = serverStoreManager;
    }

    public List<String> supportedLanguages() {
        List<String> languages = new ArrayList<>();
        for (ScriptEngineFactory factory : engineManager.getEngineFactories()) {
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
        Future<Map<String, Object>> task = executor.submit(() -> evaluate(language, script, protocol, requestPayload, serverId));
        try {
            return task.get(EXECUTE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            // 超时必须中断：失控脚本（死循环/阻塞 IO）不能继续占用线程池
            task.cancel(true);
            throw new ServiceException(MockxErrorCodeEnum.SCRIPT_EXECUTION_TIMEOUT);
        } catch (java.util.concurrent.ExecutionException e) {
            // 任务内抛出的业务异常（语言不可用/结果非对象）解包保留原分类，不并入「执行失败」
            if (e.getCause() instanceof ServiceException biz) {
                throw biz;
            }
            throw new ServiceException(MockxErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
        } catch (java.util.concurrent.CancellationException e) {
            throw new ServiceException(MockxErrorCodeEnum.SCRIPT_EXECUTION_TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(MockxErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new ServiceException(MockxErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> evaluate(String language, String script, String protocol,
                                         Map<String, Object> requestPayload, Long serverId) throws Exception {
        ScriptEngine engine = engineManager.getEngineByName(language);
        if (engine == null) throw new ServiceException(MockxErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE, language);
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
        if (result == null) throw new ServiceException(MockxErrorCodeEnum.SCRIPT_EXECUTION_FAILED);
        return new LinkedHashMap<>(result);
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
