package io.mockx.service.web;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 审计基础设施配置（2026-12-23 方案 E，AOP 形态）：切面经 @Component 生效；本类承载
 * 启动期覆盖守卫——扫 RequestMappingHandlerMapping 的全部写端点，缺 {@link Audited}
 * 注解且不在豁免清单者，启动即失败（审计覆盖面=机检保证，不靠埋点纪律）。
 */
@Configuration
public class WebAuditConfig {

    /** 有意不审的写端点（干跑/噪声），键 = [METHOD] [完整路由模式]。 */
    static final Map<String, String> EXCLUDED = Map.ofEntries(
            Map.entry("[POST] [/api/auth/login]", "认证会话噪声"),
            Map.entry("[POST] [/api/auth/logout]", "认证会话噪声"),
            Map.entry("[POST] [/api/auth/register]", "显式通道 recordRegister"),
            Map.entry("[POST] [/api/servers/{id}/requests/verify]", "干跑无状态变更"),
            Map.entry("[POST] [/api/endpoints/{endpointId}/scenes/dry-run]", "干跑无状态变更"),
            Map.entry("[POST] [/api/conversations/{id}/mock-plans/{planId}/validate]", "干跑无状态变更"),
            Map.entry("[POST] [/api/conversations/{id}/messages]", "高频会话内容流（会话自身留痕）"),
            Map.entry("[POST] [/api/conversations/{id}/messages (multipart)]", "高频会话内容流（multipart 重载）"),
            Map.entry("[POST] [/api/conversations/{id}/agent-runs/{runId}/cancel]", "运行时控制噪声"));

    @Bean
    public ApplicationRunner auditCoverageGuard(
            @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings) {
        return args -> {
            List<String> offenders = new ArrayList<>();
            mappings.getHandlerMethods().forEach((info, handler) -> {
                var methods = info.getMethodsCondition().getMethods();
                boolean write = methods.stream().anyMatch(m -> m == RequestMethod.POST
                        || m == RequestMethod.PUT || m == RequestMethod.DELETE || m == RequestMethod.PATCH);
                if (!write || handler.hasMethodAnnotation(Audited.class)) {
                    return;
                }
                String methodStr = methods.toString();
                String patterns = info.getPathPatternsCondition() != null
                        ? info.getPathPatternsCondition().getPatternValues().toString()
                        : String.valueOf(info.getPatternsCondition());
                String key = methodStr + " " + patterns;
                if (EXCLUDED.containsKey(key) || EXCLUDED.containsKey(key.replace(" (multipart)", ""))) {
                    return;
                }
                offenders.add(handler.getBeanType().getSimpleName() + "." + handler.getMethod().getName() + " -> " + key
                        + "  期望: " + EXCLUDED.getOrDefault(key, "补充 @Audited 或加入豁免清单"));
            });
            if (!offenders.isEmpty()) {
                throw new IllegalStateException("写端点缺 @Audited 审计事件（覆盖守卫）：\n" + String.join("\n", offenders));
            }
        };
    }
}
