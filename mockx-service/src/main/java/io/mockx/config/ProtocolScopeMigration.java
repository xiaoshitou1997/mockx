package io.mockx.config;

import io.mockx.repository.ProtocolScopeMigrationRepository;
import io.mockx.service.ServerManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * V2.8 protocol-scope migration: idempotently removes legacy MQTT servers and all
 * cascaded resources.
 *
 * <p>Background: MQTT brokers are message infrastructure with no server-mock
 * semantics to substitute, so they left the mock scope in V2.8 (PRD §2.1 / revision
 * V2.8). This migration covers the upgrade path of persistent deployments — it does
 * not rely on dev-only {@code ddl-auto: create-drop} to wipe the database.</p>
 *
 * <p>Ordering: {@code @Order(0)} runs before {@link ServerStartupInitializer} (which
 * must not try to restart a deleted server) and other unordered runners. The
 * {@code server_id} columns of the AI-domain tables (conversations/
 * conversation_messages/agent_runs/mock_plans) are NOT NULL with no nullable
 * reference, so they go with the cascade delete; that semantics was confirmed in the
 * PRD V2.8 revision. Attachments lose only their DB rows; OSS objects are not
 * cleaned (same as the existing ServerService.delete behavior). Re-runs are no-ops.</p>
 */
@Component
@Order(0)
public class ProtocolScopeMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProtocolScopeMigration.class);

    private final ProtocolScopeMigrationRepository migrationRepository;
    private final ServerManager serverManager;
    private final ObjectProvider<ProtocolScopeMigration> selfProvider;

    public ProtocolScopeMigration(ProtocolScopeMigrationRepository migrationRepository,
                                  ServerManager serverManager,
                                  ObjectProvider<ProtocolScopeMigration> selfProvider) {
        this.migrationRepository = migrationRepository;
        this.serverManager = serverManager;
        // The provider resolves the proxied bean lazily inside run(); resolving it at
        // construction time would hit BeanCurrentlyInCreationException (self reference).
        this.selfProvider = selfProvider;
    }

    private ProtocolScopeMigration self() {
        return selfProvider.getIfAvailable(() -> this);
    }

    @Override
    public void run(ApplicationArguments args) {
        // Each block runs in its own transaction (self-injected proxy): Hibernate 7 (Boot 4)
        // generates CHECK constraints for enum columns, and H2 throws constraint violations
        // on probe queries containing the retired value. The constraint's presence means
        // this is a post-migration fresh install (no MQTT rows possible); the violation must
        // not poison a surrounding transaction (rollback-only), so the catch lives outside
        // the transactional boundary.
        try {
            self().migrateServersInTransaction();
        } catch (DataIntegrityViolationException e) {
            log.info("Protocol scope migration: probe query rejected by protocol CHECK constraint "
                    + "(fresh install without MQTT history), skipping servers block");
        }
        try {
            self().migrateTemplatesInTransaction();
        } catch (DataIntegrityViolationException e) {
            log.info("Protocol scope migration: probe query rejected by protocol CHECK constraint, skipping templates block");
        }
    }

    @Transactional
    public void migrateServersInTransaction() {
        migrateServers();
    }

    @Transactional
    public void migrateTemplatesInTransaction() {
        migrateTemplates();
    }

    private void migrateServers() {
        List<Long> ids = migrationRepository.findMqttServerIds();
        if (ids.isEmpty()) {
            return;
        }
        int scenes = migrationRepository.deleteScenesByServerIds(ids);
        int endpoints = migrationRepository.deleteEndpointsByServerIds(ids);
        int requestLogs = migrationRepository.deleteRequestLogsByServerIds(ids);
        int attachments = migrationRepository.deleteAttachmentsByServerIds(ids);
        int runOperations = migrationRepository.deleteAgentRunOperationsByServerIds(ids);
        int agentRuns = migrationRepository.deleteAgentRunsByServerIds(ids);
        int messages = migrationRepository.deleteConversationMessagesByServerIds(ids);
        int conversations = migrationRepository.deleteConversationsByServerIds(ids);
        int mockPlans = migrationRepository.deleteMockPlansByServerIds(ids);
        int servers = migrationRepository.deleteServers(ids);
        for (Long id : ids) {
            try {
                serverManager.destroyCache(id);
            } catch (Exception e) {
                // Cache cleanup is defensive (e.g. Redis unavailable); it must not
                // abort the migration or block application startup.
                log.warn("Protocol scope migration: failed to clean cache of server {}, ignored: {}", id, e.getMessage());
            }
        }
        log.info("Protocol scope migration: deleted {} MQTT servers (endpoints={} scenes={} request_logs={} "
                        + "attachments={} agent_runs={} agent_run_operations={} conversations={} "
                        + "conversation_messages={} mock_plans={})",
                servers, endpoints, scenes, requestLogs, attachments, agentRuns,
                runOperations, conversations, messages, mockPlans);
    }

    private void migrateTemplates() {
        int templates = migrationRepository.deleteMqttTemplateScenes();
        templates += migrationRepository.deleteMqttTemplateEndpoints();
        templates += migrationRepository.deleteMqttTemplates();
        if (templates > 0) {
            log.info("Protocol scope migration: deleted {} MQTT template rows", templates);
        }
    }
}
