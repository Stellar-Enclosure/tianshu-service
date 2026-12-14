package top.egon.cola.component.tianshu.admin.contract;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class DdcProfileParityTest {

    private static final String OUTBOX_PREFIX = "egon.cola.component.transactional-outbox.";
    private static final List<String> ADMIN_PROFILES = List.of(
            "application.yml", "application-local.yml", "application-test.yml");
    private static final String TIANSHU_PREFIX = "egon.cola.component.tianshu.";
    private static final String RPC_CREDENTIALS_PROFILE =
            "yuheng-service/deployment/tianshu-rpc-credentials.yml";
    private static final String SAMPLE_PROFILE =
            "tianshu-service/stellar-enclosure-tianshu-test/src/main/resources/application.yml";
    private static final List<String> DIRECT_CALLER_PROFILES = List.of(
            "yuheng-service/stellar-enclosure-yuheng-test/stellar-enclosure-yuheng-test-mcp-provider/src/main/resources/application.yml",
            "yuheng-service/stellar-enclosure-yuheng-test/stellar-enclosure-yuheng-test-rpc-consumer/src/main/resources/application.yml",
            "yuheng-service/stellar-enclosure-yuheng-test/stellar-enclosure-yuheng-test-tianquan-shoubing-backend/src/main/resources/application.yml",
            "yuheng-service/stellar-enclosure-yuheng-test/stellar-enclosure-yuheng-test-webflux-http-provider/src/main/resources/application.yml",
            "yuheng-service/stellar-enclosure-yuheng-test/stellar-enclosure-yuheng-test-rpc-provider/src/main/resources/application.yml",
            "yuheng-service/stellar-enclosure-yuheng-test/stellar-enclosure-yuheng-test-http-provider/src/main/resources/application.yml",
            "yuheng-service/stellar-enclosure-yuheng-biz-gateway/src/main/resources/application-operations.yml",
            "yuheng-service/stellar-enclosure-yuheng-biz-gateway/src/main/resources/application.yml",
            "yuheng-service/stellar-enclosure-yuheng-mcp-gateway/src/main/resources/application-operations.yml",
            "yuheng-service/stellar-enclosure-yuheng-mcp-gateway/src/main/resources/application.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-web/stellar-enclosure-source-web-starter/src/main/resources/application-prod.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-web/stellar-enclosure-source-web-starter/src/main/resources/application-test.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-web/stellar-enclosure-source-web-starter/src/main/resources/application-dev.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-web/stellar-enclosure-source-web-starter/src/main/resources/application.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-service/stellar-enclosure-source-service-starter/src/main/resources/application-prod.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-service/stellar-enclosure-source-service-starter/src/main/resources/application-test.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-service/stellar-enclosure-source-service-starter/src/main/resources/application-dev.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-service/stellar-enclosure-source-service-starter/src/main/resources/application.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-light/src/main/resources/application-prod.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-light/src/main/resources/application-test.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-light/src/main/resources/application-dev.yml",
            "Stellar-Enclosure-COLA/source-projects/stellar-enclosure-source-light/src/main/resources/application.yml");

    @Test
    void operationLogCaptureAndTargetAreIndependentlyDisabledByDefault() {
        Properties shared = load("egon-tianshu-persistence.yml");
        String prefix = "egon.cola.component.mybatis-plus.operation-log.";
        assertThat(shared.getProperty(prefix + "enabled")).isEqualTo("${TIANSHU_OPERATION_LOG_ENABLED:false}");
        assertThat(shared.getProperty(prefix + "write-mode")).isEqualTo("OUTBOX");
        assertThat(shared.getProperty(prefix + "target.enabled"))
                .isEqualTo("${TIANSHU_OPERATION_LOG_TARGET_ENABLED:false}");
    }

    @Test
    void migratedAdminProfilesDoNotReintroduceTheLegacyRedisIdentity() {
        Path root = repositoryRoot();
        for (String module : List.of("yuheng", "yaoguang", "tianquan-shoubing", "tianquan-jianshen")) {
            Path resources = root.resolve(module + "-service/stellar-enclosure-" + module + "-admin/src/main/resources");
            if (!Files.isDirectory(resources)) {
                continue;
            }
            for (String profile : List.of("application.yml", "application-local.yml")) {
                Path file = resources.resolve(profile);
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                assertThat(load(file).getProperty(TIANSHU_PREFIX + "redis.username"))
                        .as(module + " " + profile).isNull();
            }
        }
    }

    @Test
    void transactionalOutboxKeySetMatchesAcrossProfilesAndTestPollingIsDisabled() {
        Map<String, Properties> profiles = ADMIN_PROFILES.stream()
                .collect(Collectors.toMap(profile -> profile, this::load));
        Set<String> expectedKeys = keys(profiles.get("application.yml"));

        assertThat(keys(profiles.get("application-local.yml"))).isEqualTo(expectedKeys);
        assertThat(keys(profiles.get("application-test.yml"))).isEqualTo(expectedKeys);
        assertThat(profiles.get("application.yml").getProperty(OUTBOX_PREFIX + "enabled")).isEqualTo("true");
        assertThat(profiles.get("application-local.yml").getProperty(OUTBOX_PREFIX + "polling.enabled"))
                .isEqualTo("true");
        assertThat(profiles.get("application-test.yml").getProperty(OUTBOX_PREFIX + "polling.enabled"))
                .isEqualTo("false");
        assertThat(profiles.get("application.yml").getProperty(OUTBOX_PREFIX + "payload.max-bytes"))
                .isEqualTo("8MB");
        assertThat(profiles.get("application.yml").getProperty(OUTBOX_PREFIX + "retry.max-attempts"))
                .isEqualTo("10");
        assertThat(profiles.get("application.yml").getProperty(OUTBOX_PREFIX + "delivery.lease-duration"))
                .isEqualTo("60s");
    }

    @Test
    void directTianshuCallerProfilesRequireTenantAndRedisAclIdentityWithoutEnablingAiByDefault() {
        Path repositoryRoot = repositoryRoot();
        for (String profile : DIRECT_CALLER_PROFILES) {
            Path file = repositoryRoot.resolve(profile);
            if (!Files.isRegularFile(file)) {
                continue;
            }
            Properties properties = load(file);
            if (properties.getProperty(TIANSHU_PREFIX + "tenant-id") == null
                    && properties.getProperty(TIANSHU_PREFIX + "redis.username") == null) {
                continue;
            }
            if (properties.getProperty(TIANSHU_PREFIX + "tenant-id") != null) {
                assertThat(properties.getProperty(TIANSHU_PREFIX + "tenant-id"))
                        .as(profile + " tenant id")
                        .isEqualTo("${TIANSHU_TENANT_ID:}");
            }
            if (properties.getProperty(TIANSHU_PREFIX + "redis.username") != null) {
                assertThat(properties.getProperty(TIANSHU_PREFIX + "redis.username"))
                        .as(profile + " Redis ACL username")
                        .isEqualTo("${TIANSHU_REDIS_USERNAME:}");
            }
            assertThat(properties.getProperty(TIANSHU_PREFIX + "prompt.enabled", "false"))
                    .as(profile + " Prompt default")
                    .isEqualTo("false");
            assertThat(properties.getProperty(TIANSHU_PREFIX + "skill.enabled", "false"))
                    .as(profile + " Skill default")
                    .isEqualTo("false");
        }
    }

    @Test
    void sampleDeliveryRequiresAnOptInAndHasNoPhysicalRegistryConfiguration() {
        Properties sample = load(repositoryRoot().resolve(SAMPLE_PROFILE));

        assertThat(sample.getProperty(TIANSHU_PREFIX + "enabled")).isEqualTo("${TIANSHU_ENABLED:false}");
        assertThat(sample.getProperty(TIANSHU_PREFIX + "delivery.enabled")).isEqualTo("${TIANSHU_ENABLED:false}");
        assertThat(sample.getProperty(TIANSHU_PREFIX + "tenant-id")).isEqualTo("${TIANSHU_TENANT_ID:}");
        assertThat(sample.stringPropertyNames()).noneMatch(key -> List.of("redis.", "rpc.", "lease.", "registry.")
                .stream().anyMatch(prefix -> key.startsWith(TIANSHU_PREFIX + prefix)));
    }

    @Test
    void nativeProfilesDeclareNoLegacySigningConfiguration() {
        for (String profile : List.of("application.yml", "application-local.yml", "application-test.yml", "application-si-catalog.yml")) {
            assertThat(load(profile).stringPropertyNames()).as(profile)
                    .noneMatch(key -> key.startsWith(TIANSHU_PREFIX + "admin.rpc.")
                            || key.startsWith(TIANSHU_PREFIX + "admin.tenancy.credential-bindings"));
        }
    }

    @Test
    void callerOverrideDoesNotGrantManagementWritesToRuntimeCredentials() {
        Path file = repositoryRoot().resolve(RPC_CREDENTIALS_PROFILE);
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isRegularFile(file));
        Properties callerOverride = load(file);
        assertThat(callerOverride.getProperty(TIANSHU_PREFIX + "admin.rpc.credentials[0].allowed-operations"))
                .isNotNull().contains("AI_READ")
                .doesNotContain("MANAGEMENT_CONFIG_WRITE", "MANAGEMENT_PUBLISH");
        assertThat(callerOverride.getProperty(TIANSHU_PREFIX + "admin.rpc.credentials[3].allowed-operations"))
                .isNotNull().contains("AI_READ")
                .doesNotContain("MANAGEMENT_CONFIG_WRITE", "MANAGEMENT_PUBLISH");
    }

    private Properties load(String profile) {
        YamlPropertiesFactoryBean loader = new YamlPropertiesFactoryBean();
        loader.setResources(new ClassPathResource(profile));
        Properties properties = loader.getObject();
        if (properties == null) {
            throw new IllegalStateException("Cannot load Tianshu profile " + profile);
        }
        return properties;
    }

    private Properties load(Path profile) {
        YamlPropertiesFactoryBean loader = new YamlPropertiesFactoryBean();
        loader.setResources(new FileSystemResource(profile));
        Properties properties = loader.getObject();
        if (properties == null) {
            throw new IllegalStateException("Cannot load Tianshu caller profile " + profile);
        }
        return properties;
    }

    private Path repositoryRoot() {
        Path current = Path.of("").toAbsolutePath().normalize();
        while (current != null && !Files.isDirectory(current.resolve("Stellar-Enclosure-COLA/source-projects"))) {
            current = current.getParent();
        }
        if (current == null) throw new IllegalStateException("Cannot locate Stellar-Enclosure sibling workspace");
        return current;
    }

    private Set<String> keys(Properties properties) {
        return properties.stringPropertyNames().stream()
                .filter(key -> key.startsWith(OUTBOX_PREFIX))
                .collect(Collectors.toSet());
    }
}
