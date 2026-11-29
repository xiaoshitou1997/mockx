package io.mockx.config;

import io.mockx.repository.ProtocolScopeMigrationRepository;
import io.mockx.service.ServerManager;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.jpa.HibernatePersistenceProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * V2.8 protocol-scope migration (ProtocolScopeMigration) behavior tests:
 * verifies the cascade-delete SQL logic and idempotency against a minimal H2 schema.
 *
 * <p>The repository is a real JPA proxy backed by an EntityManagerFactory over the
 * same in-memory H2 database, so the native queries in
 * {@link ProtocolScopeMigrationRepository} execute exactly as in production.</p>
 */
class ProtocolScopeMigrationTest {

    private JdbcTemplate jdbc;
    private ServerManager serverManager;
    private EntityManagerFactory entityManagerFactory;
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        DataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:mockx_migration;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(dataSource);
        serverManager = mock(ServerManager.class);
        // Named in-memory H2 (DB_CLOSE_DELAY=-1) survives across test methods within the
        // same JVM; drop everything first, then build the minimal schema.
        jdbc.execute("DROP ALL OBJECTS");
        createTables();

        LocalContainerEntityManagerFactoryBean factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setPackagesToScan("io.mockx.entity");
        factoryBean.setPersistenceProvider(new HibernatePersistenceProvider());
        HibernateJpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
        vendorAdapter.setDatabasePlatform("org.hibernate.dialect.H2Dialect");
        factoryBean.setJpaVendorAdapter(vendorAdapter);
        Map<String, Object> jpaProps = new HashMap<>();
        jpaProps.put("hibernate.hbm2ddl.auto", "none");
        factoryBean.setJpaPropertyMap(jpaProps);
        factoryBean.afterPropertiesSet();
        entityManagerFactory = factoryBean.getObject();

        JpaTransactionManager txManager = new JpaTransactionManager();
        txManager.setEntityManagerFactory(factoryBean.getObject());
        transactionTemplate = new TransactionTemplate(txManager);
    }

    @AfterEach
    void tearDown() {
        if (entityManagerFactory != null) {
            entityManagerFactory.close();
        }
    }

    private ProtocolScopeMigration migration() {
        // Shared transaction-bound EntityManager: joins the TransactionTemplate-managed
        // transaction, so @Modifying queries see an active transaction.
        EntityManager sharedEm = SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory);
        JpaRepositoryFactory factory = new JpaRepositoryFactory(sharedEm);
        ProtocolScopeMigrationRepository repository = factory
                .getRepository(ProtocolScopeMigrationRepository.class);
        return new ProtocolScopeMigration(repository, serverManager,
                new org.springframework.beans.factory.ObjectProvider<ProtocolScopeMigration>() {
            @Override
            public ProtocolScopeMigration getObject() {
                return null;
            }

            @Override
            public ProtocolScopeMigration getIfAvailable() {
                return null;
            }
        });
    }

    private void runInTransaction() {
        transactionTemplate.executeWithoutResult(status -> migration().run(null));
    }

    private void createTables() {
        jdbc.execute("CREATE TABLE servers (id BIGINT PRIMARY KEY, protocol VARCHAR(16))");
        jdbc.execute("CREATE TABLE endpoints (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE scenes (id BIGINT PRIMARY KEY, endpoint_id BIGINT)");
        jdbc.execute("CREATE TABLE request_logs (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE attachments (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE conversations (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE conversation_messages (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE agent_runs (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE agent_run_operations (id BIGINT PRIMARY KEY, agent_run_id BIGINT)");
        jdbc.execute("CREATE TABLE mock_plans (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE templates (id BIGINT PRIMARY KEY, protocol VARCHAR(16))");
        jdbc.execute("CREATE TABLE template_endpoints (id BIGINT PRIMARY KEY, template_id BIGINT)");
        jdbc.execute("CREATE TABLE template_scenes (id BIGINT PRIMARY KEY, template_endpoint_id BIGINT)");
    }

    private void seed() {
        // MQTT domain
        jdbc.update("INSERT INTO servers VALUES (1, 'MQTT')");
        jdbc.update("INSERT INTO servers VALUES (2, 'MQTT')");
        jdbc.update("INSERT INTO endpoints VALUES (11, 1)");
        jdbc.update("INSERT INTO scenes VALUES (21, 11)");
        jdbc.update("INSERT INTO request_logs VALUES (31, 1)");
        jdbc.update("INSERT INTO attachments VALUES (41, 1)");
        jdbc.update("INSERT INTO conversations VALUES (51, 2)");
        jdbc.update("INSERT INTO conversation_messages VALUES (61, 2)");
        jdbc.update("INSERT INTO agent_runs VALUES (71, 2)");
        jdbc.update("INSERT INTO agent_run_operations VALUES (81, 71)");
        jdbc.update("INSERT INTO mock_plans VALUES (91, 2)");
        jdbc.update("INSERT INTO templates VALUES (101, 'MQTT')");
        jdbc.update("INSERT INTO template_endpoints VALUES (111, 101)");
        jdbc.update("INSERT INTO template_scenes VALUES (121, 111)");
        // Retained domain
        jdbc.update("INSERT INTO servers VALUES (3, 'HTTP')");
        jdbc.update("INSERT INTO endpoints VALUES (12, 3)");
        jdbc.update("INSERT INTO scenes VALUES (22, 12)");
        jdbc.update("INSERT INTO request_logs VALUES (32, 3)");
        jdbc.update("INSERT INTO conversations VALUES (52, 3)");
        jdbc.update("INSERT INTO conversation_messages VALUES (62, 3)");
        jdbc.update("INSERT INTO agent_runs VALUES (72, 3)");
        jdbc.update("INSERT INTO agent_run_operations VALUES (82, 72)");
        jdbc.update("INSERT INTO mock_plans VALUES (92, 3)");
        jdbc.update("INSERT INTO templates VALUES (102, 'HTTP')");
        jdbc.update("INSERT INTO template_endpoints VALUES (112, 102)");
        jdbc.update("INSERT INTO template_scenes VALUES (122, 112)");
    }

    private long count(String table) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return n == null ? 0 : n;
    }

    @Test
    void deletesMqttResourcesAndKeepsRetainedProtocols() {
        seed();

        runInTransaction();

        assertEquals(1, count("servers"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM servers WHERE protocol = 'MQTT'", Long.class));
        assertEquals(1, count("endpoints"));
        assertEquals(1, count("scenes"));
        assertEquals(1, count("request_logs"));
        assertEquals(0, count("attachments"));
        assertEquals(1, count("conversations"));
        assertEquals(1, count("conversation_messages"));
        assertEquals(1, count("agent_runs"));
        assertEquals(1, count("agent_run_operations"));
        assertEquals(1, count("mock_plans"));
        assertEquals(1, count("templates"));
        assertEquals(1, count("template_endpoints"));
        assertEquals(1, count("template_scenes"));
        verify(serverManager).destroyCache(1L);
        verify(serverManager).destroyCache(2L);
    }

    @Test
    void reRunIsIdempotent() {
        seed();

        runInTransaction();
        runInTransaction();

        assertEquals(1, count("servers"));
        assertEquals(1, count("endpoints"));
        assertEquals(1, count("templates"));
    }

    @Test
    void cacheEvictionFailureDoesNotAbortMigration() {
        seed();
        // Regression (found in real-PG verification on 2026-10-19): destroyCache throws
        // when Redis is down, which used to skip template deletion and fail startup.
        // Cache cleanup must be best-effort.
        doThrow(new RuntimeException("redis down")).when(serverManager).destroyCache(anyLong());

        assertDoesNotThrow(this::runInTransaction);

        assertEquals(1, count("servers"));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM templates WHERE protocol = 'MQTT'", Long.class));
        assertEquals(1, count("templates"));
        assertEquals(1, count("template_endpoints"));
        assertEquals(1, count("template_scenes"));
    }

    @Test
    void noMqttRowsIsNoOp() {
        jdbc.update("INSERT INTO servers VALUES (3, 'HTTP')");
        jdbc.update("INSERT INTO templates VALUES (102, 'HTTP')");

        runInTransaction();

        assertEquals(1, count("servers"));
        assertEquals(1, count("templates"));
    }
}
