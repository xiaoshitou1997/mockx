package io.mockx.service.config;

import org.slf4j.MDC;

import java.util.HashMap;
import java.util.Map;

public final class RequestContext {

    public static final String REQUEST_ID_KEY = "requestId";

    public static final String TRACE_ID_KEY = "traceId";

    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    private RequestContext() {
    }

    public static String currentRequestId() {
        String requestId = MDC.get(REQUEST_ID_KEY);
        return requestId == null || requestId.isBlank() ? null : requestId;
    }

    public static String currentTraceId() {
        String traceId = MDC.get(TRACE_ID_KEY);
        return traceId == null || traceId.isBlank() ? null : traceId;
    }

    public static void put(String traceId, String requestId) {
        MDC.put(TRACE_ID_KEY, traceId);
        MDC.put(REQUEST_ID_KEY, requestId);
    }

    public static void clear() {
        MDC.remove(TRACE_ID_KEY);
        MDC.remove(REQUEST_ID_KEY);
    }

    public static void beginTrace(String traceId) {
        put(traceId, traceId);
    }

    public static Runnable wrap(Runnable task) {
        Map<String, String> context = capture();
        return () -> {
            restore(context);
            try {
                task.run();
            } finally {
                clear();
            }
        };
    }

    public static Map<String, String> capture() {
        Map<String, String> context = new HashMap<>();
        String traceId = currentTraceId();
        if (traceId != null) {
            context.put(TRACE_ID_KEY, traceId);
        }
        String requestId = currentRequestId();
        if (requestId != null) {
            context.put(REQUEST_ID_KEY, requestId);
        }
        return context;
    }

    public static void restore(Map<String, String> context) {
        clear();
        String traceId = context.get(TRACE_ID_KEY);
        if (traceId != null) {
            MDC.put(TRACE_ID_KEY, traceId);
        }
        String requestId = context.get(REQUEST_ID_KEY);
        if (requestId != null) {
            MDC.put(REQUEST_ID_KEY, requestId);
        }
    }
}
