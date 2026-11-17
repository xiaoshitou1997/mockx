package io.mockx.protocol.fault;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 从 responsePayload 提取故障注入配置，并按 WireMock 语义计算延迟/故障。
 * <ul>
 *   <li>{@code delay}: 固定毫秒数 或 {type:fixed/uniform/lognormal, ...}</li>
 *   <li>{@code fault}: EMPTY_RESPONSE / MALFORMED_RESPONSE_CHUNK / RANDOM_DATA_THEN_CLOSE / CONNECTION_RESET_BY_PEER</li>
 * </ul>
 * 字段被消费后从 payload 移除，避免协议 handler 把它们当成业务字段回写。
 */
public final class FaultInjection {

    public static final String FAULT_EMPTY_RESPONSE = "EMPTY_RESPONSE";
    public static final String FAULT_MALFORMED_RESPONSE_CHUNK = "MALFORMED_RESPONSE_CHUNK";
    public static final String FAULT_RANDOM_DATA_THEN_CLOSE = "RANDOM_DATA_THEN_CLOSE";
    public static final String FAULT_CONNECTION_RESET_BY_PEER = "CONNECTION_RESET_BY_PEER";

    private FaultInjection() {
    }

    /**
     * 计算延迟毫秒数（0 表示无延迟）。支持 Number / {type:fixed,ms} / {type:uniform,lower,upper} / {type:lognormal,median,sigma}。
     */
    public static long resolveDelay(Object delaySpec) {
        if (delaySpec == null) return 0L;
        if (delaySpec instanceof Number) return Math.max(0L, ((Number) delaySpec).longValue());
        if (delaySpec instanceof Map<?, ?>) {
            Map<?, ?> m = (Map<?, ?>) delaySpec;
            Object type = m.get("type");
            if (type == null || "fixed".equals(type)) {
                Object ms = m.get("ms");
                if (ms instanceof Number) return Math.max(0L, ((Number) ms).longValue());
            }
            if ("uniform".equals(type)) {
                long lower = num(m.get("lower"), 0);
                long upper = num(m.get("upper"), lower);
                if (upper <= lower) return lower;
                return ThreadLocalRandom.current().nextLong(lower, upper + 1);
            }
            if ("lognormal".equals(type)) {
                double median = num(m.get("median"), 100);
                double sigma = num(m.get("sigma"), 0.5);
                return Math.max(0L, Math.round(median * Math.exp(sigma * ThreadLocalRandom.current().nextGaussian())));
            }
        }
        return 0L;
    }

    /**
     * 从 responsePayload 提取并移除 delay 字段，返回延迟毫秒数。
     */
    public static long consumeDelay(Map<String, Object> responsePayload) {
        if (responsePayload == null) return 0L;
        Object delay = responsePayload.remove("delay");
        if (delay == null) delay = responsePayload.remove("fixedDelayMilliseconds");
        return resolveDelay(delay);
    }

    /**
     * 从 responsePayload 提取并移除 fault 字段，返回故障类型（可能 null）。
     */
    public static String consumeFault(Map<String, Object> responsePayload) {
        if (responsePayload == null) return null;
        Object f = responsePayload.remove("fault");
        return f == null ? null : String.valueOf(f);
    }

    private static long num(Object v, long def) {
        if (v instanceof Number) return ((Number) v).longValue();
        return def;
    }

    private static double num(Object v, double def) {
        if (v instanceof Number) return ((Number) v).doubleValue();
        return def;
    }
}
