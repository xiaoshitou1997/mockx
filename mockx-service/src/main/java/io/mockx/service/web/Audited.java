package io.mockx.service.web;

import io.mockx.service.entity.enums.AuditEventEnum;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 审计事件标注（2026-12-23 方案 E，AOP 形态）：标在写端点方法上，事件键=审计身份，
 * 与端点一一对应；文案走 dict.audit-event.* 词典（i18n）。缺注解的写端点在启动期被
 * AuditCoverageGuard 拦截（机检）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {
    AuditEventEnum value();
}
