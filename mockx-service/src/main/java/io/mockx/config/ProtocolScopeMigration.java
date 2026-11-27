package io.mockx.config;

import io.mockx.service.ServerManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * V2.8 协议范围收敛迁移：幂等删除历史 MQTT Server 及其全部级联资源。
 *
 * <p>背景：MQTT Broker 属消息基础设施，无业务服务端语义可替代，自 V2.8 起移出服务端
 * Mock 范围（PRD §2.1 / 修订记录 V2.8）。本迁移覆盖持久化部署的升级路径——不依赖
 * 开发环境 {@code ddl-auto: create-drop} 清库。</p>
 *
 * <p>执行顺序：{@code @Order(0)} 先于 {@link ServerStartupInitializer}（避免对已删除的
 * server 恢复启动）及其他无序 runner。AI 域各表（conversations/conversation_messages/
 * agent_runs/mock_plans）的 {@code server_id} 为 NOT NULL 且无引用可置空，随级联删除，
 * 该语义已在 PRD V2.8 修订中确认。附件仅删 DB 行，OSS 对象不清理（与既有
 * ServerService.delete 行为一致）。重复执行为 no-op。</p>
 */
@Component
@Order(0)
public class ProtocolScopeMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProtocolScopeMigration.class);

    private final JdbcTemplate jdbcTemplate;
    private final ServerManager serverManager;

    public ProtocolScopeMigration(JdbcTemplate jdbcTemplate, ServerManager serverManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.serverManager = serverManager;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Hibernate 7（Boot 4）起为 enum 列生成 CHECK 约束；H2 对含禁用取值的探测查询
        // 直接抛约束违例。该约束存在即说明是协议收敛后的新装库（不可能有 MQTT 历史行），
        // 此时迁移为 no-op；旧库（无约束）探测照常执行。
        try {
            migrateServers();
        } catch (DataIntegrityViolationException e) {
            log.info("协议范围迁移：探测查询被协议 CHECK 约束拒绝（新装库无 MQTT 历史数据），跳过 servers 块");
        }
        try {
            migrateTemplates();
        } catch (DataIntegrityViolationException e) {
            log.info("协议范围迁移：探测查询被协议 CHECK 约束拒绝，跳过 templates 块");
        }
    }

    private void migrateServers() {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM servers WHERE protocol = 'MQTT'", Long.class);
        if (!ids.isEmpty()) {
            String in = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
            int scenes = jdbcTemplate.update(
                    "DELETE FROM scenes WHERE endpoint_id IN (SELECT id FROM endpoints WHERE server_id IN (" + in + "))");
            int endpoints = jdbcTemplate.update("DELETE FROM endpoints WHERE server_id IN (" + in + ")");
            int requestLogs = jdbcTemplate.update("DELETE FROM request_logs WHERE server_id IN (" + in + ")");
            int attachments = jdbcTemplate.update("DELETE FROM attachments WHERE server_id IN (" + in + ")");
            int runOperations = jdbcTemplate.update(
                    "DELETE FROM agent_run_operations WHERE agent_run_id IN (SELECT id FROM agent_runs WHERE server_id IN (" + in + "))");
            int agentRuns = jdbcTemplate.update("DELETE FROM agent_runs WHERE server_id IN (" + in + ")");
            int messages = jdbcTemplate.update("DELETE FROM conversation_messages WHERE server_id IN (" + in + ")");
            int conversations = jdbcTemplate.update("DELETE FROM conversations WHERE server_id IN (" + in + ")");
            int mockPlans = jdbcTemplate.update("DELETE FROM mock_plans WHERE server_id IN (" + in + ")");
            int servers = jdbcTemplate.update("DELETE FROM servers WHERE id IN (" + in + ")");
            for (Long id : ids) {
                try {
                    serverManager.destroyCache(id);
                } catch (Exception e) {
                    // 缓存清理是防御性动作（Redis 不可用等），不得中断迁移或阻止应用启动
                    log.warn("协议范围迁移：清理 Server {} 缓存失败，忽略：{}", id, e.getMessage());
                }
            }
            log.info("协议范围迁移：已删除 MQTT Server {} 个（endpoints={} scenes={} request_logs={} "
                            + "attachments={} agent_runs={} agent_run_operations={} conversations={} "
                            + "conversation_messages={} mock_plans={}）",
                    servers, endpoints, scenes, requestLogs, attachments, agentRuns,
                    runOperations, conversations, messages, mockPlans);
        }
    }

    private void migrateTemplates() {
        int templates = jdbcTemplate.update("DELETE FROM template_scenes WHERE template_endpoint_id IN "
                + "(SELECT id FROM template_endpoints WHERE template_id IN (SELECT id FROM templates WHERE protocol = 'MQTT'))");
        templates += jdbcTemplate.update(
                "DELETE FROM template_endpoints WHERE template_id IN (SELECT id FROM templates WHERE protocol = 'MQTT')");
        templates += jdbcTemplate.update("DELETE FROM templates WHERE protocol = 'MQTT'");
        if (templates > 0) {
            log.info("协议范围迁移：已删除 MQTT 模板数据 {} 行", templates);
        }
    }
}
