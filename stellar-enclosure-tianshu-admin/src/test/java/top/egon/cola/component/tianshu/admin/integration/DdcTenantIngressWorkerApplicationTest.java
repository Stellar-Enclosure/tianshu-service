package top.egon.cola.component.tianshu.admin.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Import;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.outbox.api.OutboxMessage;
import top.egon.cola.component.outbox.api.TransactionalOutbox;
import top.egon.cola.component.outbox.delivery.DeliveryHandlerRegistry;
import top.egon.cola.component.outbox.dispatch.OutboxPoller;
import top.egon.cola.component.tianshu.admin.config.DdcConfigPublicationPolicyConfiguration.PublicationPolicyFileVO;
import top.egon.cola.component.tianshu.admin.config.DdcConfigWorkerApplicationConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcConfigWorkerApplicationConfiguration.ObserverApplication;
import top.egon.cola.component.tianshu.admin.config.DdcConfigWorkerApplicationConfiguration.PublisherApplication;
import top.egon.cola.component.tianshu.admin.dao.DdcTenantIngressManagementMapper;
import top.egon.cola.component.tianshu.admin.migration.DdcPersistenceMigrationCli;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.service.publish.DdcConfigManifestFactory.PublicationPolicyVO;
import top.egon.cola.component.tianshu.model.config.DdcConfigBaselineVO.TargetBindingVO;
import top.egon.cola.component.tianshu.model.config.DdcConfigScopeVO;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceOAuth2Client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class DdcTenantIngressWorkerApplicationTest {
    private static final String WORKER_CONFIGURATION = "DdcTenantIngressWorkerConfiguration";
    private static final String INGRESS = "egon.cola.component.tianshu.tenant-ingress.provisioning.";
    private static final String INGRESS_ENABLED = INGRESS + "enabled";
    private static final String ADMIN = "egon.cola.component.tianshu.admin.";
    private static final String IDP = "egon.cola.platform.tianquan.shoubing.";
    private static final String ISSUER = "https://issuer.worker-fixture.invalid/platform";
    private static final String FIXTURE_DATABASE = "tianshu_ingress_worker";
    private static final String FIXTURE_USER = "workerfixture";
    private static final String CONTROL_IDENTITY = "119667689788309504";
    private static final String FIXTURE_CA = """
            -----BEGIN CERTIFICATE-----
            MIIBgjCCASigAwIBAgIUTt9ktPKud6+uudZXIXxS8iN63x4wCgYIKoZIzj0EAwIw
            JzElMCMGA1UEAwwcdGlhbnNodS13b3JrZXItbG9jYWwtdGVzdC1jYTAeFw0yNjEy
            MDIxMDU3NDFaFw0zNjExMjkxMDU3NDFaMCcxJTAjBgNVBAMMHHRpYW5zaHUtd29y
            a2VyLWxvY2FsLXRlc3QtY2EwWTATBgcqhkjOPQIBBggqhkjOPQMBBwNCAAQD4uKH
            wLv1EQ5CgBA1M5UySboY0HAp0H75l391vpnDmpBlhxCIJ60DqhlwtpUJ1NNzcEQT
            8fKAGAoDq6a2CsruozIwMDAdBgNVHQ4EFgQUH1vwPiJSQhG5yufc8QM1BSe7HYsw
            DwYDVR0TAQH/BAUwAwEB/zAKBggqhkjOPQQDAgNIADBFAiBmzqK9pQcZkHdUeEvQ
            bmM5+tqnDpgfDK9Q2CP84rHuxgIhAKNnQsEcWiWDxCykmKhwa6bKbWv/260bfoLb
            4w53kJ8S
            -----END CERTIFICATE-----
            """;

    @TempDir Path scratch;

    @Test
    void publisherAloneImportsAnOptInWorkerConfiguration() {
        var publisher = PublisherApplication.class.getAnnotation(Import.class).value();
        var ingressConfigurations = Arrays.stream(publisher)
                .filter(type -> WORKER_CONFIGURATION.equals(type.getSimpleName())).toList();
        assertThat(ingressConfigurations).singleElement().satisfies(type -> {
            var enabled = type.getAnnotation(ConditionalOnProperty.class);
            assertThat(enabled).isNotNull();
            assertThat(enabled.name()).containsExactly(INGRESS_ENABLED);
            assertThat(enabled.havingValue()).isEqualTo("true");
            assertThat(enabled.matchIfMissing()).isFalse();
        });

        var observer = ObserverApplication.class.getAnnotation(Import.class).value();
        assertThat(observer).noneMatch(type -> WORKER_CONFIGURATION.equals(type.getSimpleName()));
        var scanner = new ClassPathScanningCandidateComponentProvider(true);
        assertThat(scanner.findCandidateComponents("top.egon.cola.component.tianshu.admin.config"))
                .noneMatch(candidate -> candidate.getBeanClassName().endsWith("." + WORKER_CONFIGURATION));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "TIANSHU_TENANT_INGRESS_WORKER_PG_TEST", matches = "true")
    void actualPublisherRegistersTheIngressChannelOnlyWhenFullyConfigured() throws Exception {
        var target = initializePrivatePrimary();
        var properties = publisherSettings();
        var expected = new HashSet<String>();
        try (var disabled = publisher(target, properties)) {
            var channels = disabled.getBean("deliveryHandlerRegistry", DeliveryHandlerRegistry.class).channels();
            assertThat(channels).contains("tianshu.config-rollout").doesNotContain(DdcTenantIngressChangedEvent.CHANNEL);
            expected.addAll(channels);
            assertThat(disabled.containsBean("ddcTenantIngressProvisioningService")).isFalse();
            assertThat(disabled.containsBean("idpServiceOAuth2Client")).isFalse();
        }

        putProvisioning(properties);
        assertThatThrownBy(() -> publisher(target, properties))
                .hasRootCauseMessage("TIANSHU_TENANT_INGRESS_WORKER_SERVICE_PROJECTION_REQUIRED");

        properties.put(IDP + "projection.service-credentials-file", projectedRegistrations().toString());
        properties.put(INGRESS + "authorization-endpoint.issuer", "https://other.worker-fixture.invalid/platform");
        assertThatThrownBy(() -> publisher(target, properties))
                .hasRootCauseMessage("TIANSHU_TENANT_INGRESS_WORKER_SERVICE_ISSUER_MISMATCH");

        properties.put(INGRESS + "authorization-endpoint.issuer", ISSUER);
        try (var enabled = publisher(target, properties)) {
            var registry = enabled.getBean("deliveryHandlerRegistry", DeliveryHandlerRegistry.class);
            expected.add(DdcTenantIngressChangedEvent.CHANNEL);
            assertThat(registry.channels()).containsExactlyInAnyOrderElementsOf(expected);
            assertThat(registry.required(DdcTenantIngressChangedEvent.CHANNEL))
                    .isSameAs(enabled.getBean("ddcTenantIngressDeliveryHandler"));
            assertThat(enabled.getBean("ddcTenantIngressManagementMapper")).isInstanceOf(DdcTenantIngressManagementMapper.class);
            assertThat(enabled.getBean("ddcTenantIngressManagementRepository")).isInstanceOf(DdcTenantIngressManagementRepository.class);
            assertThat(enabled.getBean("idpServiceOAuth2Client")).isInstanceOf(IdpServiceOAuth2Client.class);
            assertThat(enabled.getBean("outboxPoller", OutboxPoller.class).isRunning()).isTrue();
            assertThat(enabled.containsBean("ddcTenantIngressAcceptedMaterialReader")).isTrue();
            assertThat(enabled.containsBean("ddcTenantIngressProvisioningService")).isTrue();
            assertThat(enabled.containsBean("ddcTenantIngressPublicationService")).isFalse();
            assertThat(enabled.containsBean("idpJwtVerifier")).isFalse();
            var transactions = enabled.getBean("ddcNativeRolloutTransactionTemplate", TransactionTemplate.class);
            assertThat(transactions.getTransactionManager())
                    .isSameAs(enabled.getBean("transactionManager", PlatformTransactionManager.class));
            assertThat(transactions.getPropagationBehavior()).isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            deliverStaleWakeup(enabled, transactions);
        }
    }

    private static void deliverStaleWakeup(ConfigurableApplicationContext context, TransactionTemplate transactions) {
        var tenant = new DdcTenantContextDTO(7011L, CONTROL_IDENTITY, "fixture:publisher");
        String id = DdcTenantIngressChangedEvent.eventId(tenant.tenantId(), "missing-desired", 1, "test-one");
        var event = new DdcTenantIngressChangedEvent(id, DdcTenantIngressChangedEvent.SCHEMA_VERSION,
                "test", "test-one", "1", Instant.now());
        var outbox = context.getBean("transactionalOutbox", TransactionalOutbox.class);
        context.getBean("ddcTenantContextExecutor", DdcTenantContextExecutor.class).run(tenant, () ->
                transactions.executeWithoutResult(ignored -> outbox.enqueue(OutboxMessage.builder()
                        .messageId(id).idempotencyKey(id).channel(DdcTenantIngressChangedEvent.CHANNEL)
                        .destination("test/test-one").payload(event).contentType("application/json")
                        .schemaVersion(Integer.toString(event.schemaVersion())).header("tenantId", Long.toString(tenant.tenantId()))
                        .header("eventType", DdcTenantIngressChangedEvent.CHANNEL).build())));
        var database = new JdbcTemplate(fixtureDataSource());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(database.queryForObject(
                "SELECT status FROM egon_outbox.egon_cola_outbox_message WHERE message_id=?", String.class, id))
                .isEqualTo("SUCCEEDED"));
    }

    private static DriverManagerDataSource fixtureDataSource() {
        String url = Objects.requireNonNull(System.getenv("TIANSHU_TENANT_INGRESS_WORKER_PG_URL"));
        if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]{1,5}/" + FIXTURE_DATABASE)) {
            throw new IllegalArgumentException("A fresh, disposable loopback publisher database is required");
        }
        return new DriverManagerDataSource(url, FIXTURE_USER, "");
    }

    private Path initializePrivatePrimary() throws Exception {
        var physical = fixtureDataSource();
        var database = new JdbcTemplate(physical);
        String url = physical.getUrl();
        assertThat(database.queryForObject("""
                SELECT current_database() = 'tianshu_ingress_worker' AND NOT pg_is_in_recovery()
                  AND to_regclass('public.ddl_history') IS NULL AND to_regnamespace('egon_outbox') IS NULL
                """, Boolean.class)).isTrue();
        database.execute("CREATE SCHEMA egon_outbox");
        String yaml;
        try (var source = new ClassPathResource("egon-tianshu-persistence.yml").getInputStream()) {
            yaml = new String(source.readAllBytes(), StandardCharsets.UTF_8);
        }
        String queueRoutes = """
                egon_cola_outbox_queue_member: { type: SINGLE, data-source: tianshu_0, schema: egon_outbox }
                egon_cola_outbox_queue_lease: { type: SINGLE, data-source: tianshu_0, schema: egon_outbox }
                ddl_history:""";
        var target = Files.writeString(scratch.resolve("persistence.yml"), yaml
                .replace("            ddl_history:", queueRoutes.indent(12).stripTrailing())
                .replace("\"${TIANSHU_JDBC_URL:${spring.datasource.url}}\"", "\"" + url + "\"")
                .replace("\"${TIANSHU_DB_USERNAME:${spring.datasource.username}}\"", FIXTURE_USER)
                .replace("\"${TIANSHU_DB_PASSWORD:${spring.datasource.password}}\"", "\"\""));
        DdcPersistenceMigrationCli.main(new String[]{"initialize", "--target-config", target.toString()});
        return target;
    }

    private Map<String, Object> publisherSettings() throws Exception {
        var scope = new DdcConfigScopeVO("7011", "example", "test", "demo", "application.yml");
        var target = new TargetBindingVO("target-1", "1", "fixture-cluster", "fixture-namespace",
                "Deployment", "fixture-deployment", "fixture-uid", "app");
        var policy = new PublicationPolicyVO(scope, List.of(), List.of(target), null, Map.of(), Map.of());
        Path policyFile = scratch.resolve("fixture-policy.json");
        new ObjectMapper().writeValue(policyFile.toFile(), new PublicationPolicyFileVO("1", List.of(policy)));
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(policyFile)));
        var ca = Files.writeString(scratch.resolve("ca.crt"), FIXTURE_CA);
        var bearer = Files.writeString(scratch.resolve("kubernetes-token"), "local-fixture-token");
        var properties = new LinkedHashMap<String, Object>();
        properties.put("mybatis-plus.mapper-locations", "classpath*:mybatis/mapper/tianshu/**/*.xml,classpath*:mapper/outbox/**/*.xml");
        properties.put(ADMIN + "config-worker.test-static-machine-id-enabled", true);
        properties.put("egon.cola.component.id.machine-id", 33);
        properties.put("egon.cola.component.id.redis.enabled", false);
        properties.put("egon.cola.component.transactional-outbox.node-id", "fixture-publisher");
        properties.put("egon.cola.component.transactional-outbox.polling.enabled", true);
        properties.put("egon.cola.component.transactional-outbox.state-machine.execution-timeout", "1s");
        properties.put(ADMIN + "config-publisher.cluster-id", "fixture-cluster");
        properties.put(ADMIN + "config-publisher.api-server", "https://127.0.0.1:1");
        properties.put(ADMIN + "config-publisher.api-ca-file", ca.toString());
        properties.put(ADMIN + "config-publisher.api-token-file", bearer.toString());
        properties.put(ADMIN + "config-publication.policy-file", policyFile.toString());
        properties.put(ADMIN + "config-publication.policy-sha256", hash);
        properties.put(ADMIN + "tenancy.bindings[0].tenant-id", 7011);
        properties.put(ADMIN + "tenancy.bindings[0].identity-tenant-id", CONTROL_IDENTITY);
        properties.put(ADMIN + "tenancy.bindings[0].enabled", true);
        String binding = ADMIN + "config-delivery.bindings[0].";
        properties.put(binding + "target-binding-id", "target-1");
        properties.put(binding + "target-binding-revision", 1);
        properties.put(binding + "identity-tenant-id", CONTROL_IDENTITY);
        properties.put(binding + "client-id", "fixture-app");
        properties.put(binding + "credential-ids[0]", "fixture-registration");
        properties.put(binding + "app-id", "fixture-app");
        properties.put(binding + "source-biz-code", "example");
        properties.put(binding + "source-app-code", "demo");
        properties.put(binding + "source-environment", "test");
        properties.put(binding + "resource-uri", "https://fixture.invalid");
        properties.put(binding + "scope.tenant-id", "7011");
        properties.put(binding + "scope.biz-code", "example");
        properties.put(binding + "scope.env", "test");
        properties.put(binding + "scope.app-code", "demo");
        properties.put(binding + "scope.resource-name", "application.yml");
        properties.put(binding + "cluster-id", "fixture-cluster");
        properties.put(binding + "k8s-namespace", "fixture-namespace");
        properties.put(binding + "service-account-name", "fixture-account");
        properties.put(binding + "deployment-name", "fixture-deployment");
        properties.put(binding + "workload-uid", "fixture-uid");
        properties.put(binding + "container-name", "app");
        properties.put(binding + "pod-selector.app", "fixture-app");
        return properties;
    }

    private static void putProvisioning(Map<String, Object> properties) {
        properties.put(INGRESS_ENABLED, true);
        properties.put(INGRESS + "permission-namespace", "fixture");
        properties.put(INGRESS + "permission-environment", "test");
        properties.put(INGRESS + "portal-environment", "test");
        properties.put(IDP + "enabled", true);
        properties.put(IDP + "issuer", ISSUER);
        properties.put(IDP + "service-client.app-id", "tianshu");
        properties.put(IDP + "service-client.registration-id", "fixture-identity");
        putOwner(props(properties, INGRESS + "identity-endpoint."), "fixture-identity",
                "identity-provisions:execute", "https://identity.worker-fixture.invalid/api");
        putOwner(props(properties, INGRESS + "authorization-endpoint."), "fixture-authorization",
                "authorization-provisions:execute", "https://authorization.worker-fixture.invalid/api");
        putTokenTransport(props(properties, IDP + "transport.bindings.fixture-identity."), "fixture-identity",
                "https://identity.worker-fixture.invalid/api");
        putTokenTransport(props(properties, IDP + "transport.bindings.fixture-authorization."), "fixture-authorization",
                "https://authorization.worker-fixture.invalid/api");
    }

    private static java.util.function.BiConsumer<String, Object> props(Map<String, Object> properties, String prefix) {
        return (key, value) -> properties.put(prefix + key, value);
    }

    private static void putOwner(java.util.function.BiConsumer<String, Object> set, String registration, String path, String audience) {
        set.accept("url", "https://127.0.0.1:1/internal/v1/tenant-ingress/" + path);
        set.accept("registration-id", registration);
        set.accept("app-id", "tianshu");
        set.accept("issuer", ISSUER);
        set.accept("audience", audience);
        set.accept("context", "PLATFORM");
    }

    private static void putTokenTransport(java.util.function.BiConsumer<String, Object> set, String registration, String audience) {
        set.accept("version", 1);
        set.accept("canonical-issuer", ISSUER);
        set.accept("canonical-endpoint", ISSUER + "/oauth2/token");
        set.accept("registration-id", registration);
        set.accept("resource", audience);
        set.accept("operation", "TOKEN");
        set.accept("method", "POST");
        set.accept("path", "/platform/oauth2/token");
        set.accept("namespace", "fixture-namespace");
        set.accept("service", "fixture-token-service");
        set.accept("port", 18120);
        set.accept("transport", "HTTP");
    }

    private Path projectedRegistrations() throws Exception {
        var json = new ObjectMapper();
        var root = json.createObjectNode();
        var registrations = root.putArray("registrations");
        for (String id : List.of("fixture-identity", "fixture-authorization")) {
            registrations.addObject().put("registrationId", id).put("issuer", ISSUER)
                    .put("tokenUri", ISSUER + "/oauth2/token").put("clientId", id + "-client")
                    .put("clientSecret", "local-fixture-credential").put("credentialVersion", 1);
        }
        Path projected = scratch.resolve("service-credentials.json");
        json.writeValue(projected.toFile(), root);
        return projected;
    }

    private static ConfigurableApplicationContext publisher(Path target, Map<String, Object> properties) {
        var application = DdcConfigWorkerApplicationConfiguration.application("config-publisher");
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        application.setEnvironment(environment);
        application.setDefaultProperties(properties);
        application.setRegisterShutdownHook(false);
        return application.run("--spring.config.location=" + target.toUri(), "--spring.profiles.active=local");
    }
}
