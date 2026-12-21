package io.mockx.service.service;

import io.mockx.service.config.AppProperties;
import io.mockx.service.entity.SystemSettingEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.repository.SystemSettingRepository;
import io.mockx.service.request.admin.UpdateSettingsReq;
import io.mockx.service.response.admin.GetSettingsResp;
import io.mockx.service.service.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/**
 * 系统设置（平台设计 D2）：运行时可变配置。读=DB 行为准、无行回落 AppProperties 初始缺省；
 * 写=管理台 PUT（SUPER/OPS），审计 SETTINGS_UPDATE。
 */
@Service
public class SettingsService {

    /** 开放自助注册开关（D1 批设计稿 §2.1）。 */
    public static final String KEY_REGISTRATION_ENABLED = "registration.enabled";

    private final SystemSettingRepository systemSettingRepository;
    private final AppProperties appProperties;
    private final AuditLogService auditLogService;

    public SettingsService(SystemSettingRepository systemSettingRepository,
                           AppProperties appProperties,
                           AuditLogService auditLogService) {
        this.systemSettingRepository = systemSettingRepository;
        this.appProperties = appProperties;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public GetSettingsResp get() {
        return new GetSettingsResp(registrationEnabled());
    }

    @Transactional
    public void update(UpdateSettingsReq request) {
        SystemSettingEntity setting = upsertBool(KEY_REGISTRATION_ENABLED, request.getRegistrationEnabled());
        // resourceId=设置行自身 id（audit_logs.resource_id 非空约束；公告审计同形态）
        auditLogService.recordAdmin(AuditActionEnum.SETTINGS_UPDATE, AuditResourceTypeEnum.SETTING,
                setting.getId(), KEY_REGISTRATION_ENABLED);
    }

    /** 注册开关判定：DB 行优先，无行回落初始缺省。 */
    @Transactional(readOnly = true)
    public boolean registrationEnabled() {
        return getBool(KEY_REGISTRATION_ENABLED, appProperties.isRegistrationEnabled());
    }

    private boolean getBool(String key, boolean defaultValue) {
        return systemSettingRepository.findByKey(key)
                .map(setting -> Boolean.parseBoolean(setting.getValue()))
                .orElse(defaultValue);
    }

    private SystemSettingEntity upsertBool(String key, boolean value) {
        SystemSettingEntity setting = systemSettingRepository.findByKey(key).orElseGet(SystemSettingEntity::new);
        setting.setKey(key);
        setting.setValue(String.valueOf(value));
        setting.setUpdatedBy(SecurityUtils.currentUserId());
        return systemSettingRepository.save(setting);
    }
}
