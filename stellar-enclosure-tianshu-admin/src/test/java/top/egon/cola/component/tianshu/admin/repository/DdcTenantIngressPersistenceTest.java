package top.egon.cola.component.tianshu.admin.repository;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusInnerInterceptorAutoConfiguration;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusAutoConfiguration;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaShardingAutoConfiguration;
import top.egon.cola.component.common.mybatis.ddl.EgonColaDdlManifestBO;
import top.egon.cola.component.common.mybatis.ddl.EgonColaDdlTargetBO;
import top.egon.cola.component.common.mybatis.ddl.EgonColaPostgreDdlRunner;
import top.egon.cola.component.common.mybatis.model.EgonColaIdentifierGenerator;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressPersistenceGuard;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.dao.DdcTenantIngressSnapshotMapper;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.KnownRevisionBO;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcTenantIngressSnapshotRepositoryImpl;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantAdminProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantBindingDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.component.tianshu.admin.service.config.DdcTenantIngressLeaseService;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotStateEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotKnownDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseRequestDTO;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.*;

class DdcTenantIngressPersistenceTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "TIANSHU_TENANT_INGRESS_PG_TEST", matches = "true")
    void usesManagedDdlAndAValidatedPrimaryBatchWithoutCrossingTenantOrEnvironment() throws Exception {
        String url = Objects.requireNonNull(System.getenv("TIANSHU_TENANT_INGRESS_PG_URL"));
        if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]{1,5}/tianshu_ingress")) {
            throw new IllegalArgumentException("A fresh, disposable loopback ingress database is required");
        }
        var physical = new DriverManagerDataSource(url, "phase2fixture", "");
        var db = new JdbcTemplate(physical);
        assertThat(db.queryForObject("SELECT to_regclass('public.ddl_history') IS NULL AND NOT pg_is_in_recovery()",
                Boolean.class)).isTrue();
        // ShardingSphere captures physical table metadata on startup, just as in the deployed DDL-first flow.
        var fingerprint = new AtomicReference<String>();
        runner(url).run(context -> {
            assertThat(context).hasNotFailed();
            fingerprint.set(context.getBean("egonColaShardingRouteFingerprint", String.class));
        });
        applyManagedDdl(physical, fingerprint.get());
        insertBinding(db, 1, 101, "test", HOST);
        insertBinding(db, 2, 102, "test", HOST);
        insertBinding(db, 3, 101, "other", HOST);
        var material = row(1, 1, 1, false);
        insertSnapshot(db, 4, 101, 1, material);
        insertSnapshot(db, 5, 102, 2, row(2, 1, 1, false));
        insertSnapshot(db, 6, 101, 3, row(3, 1, 1, false));
        runner(url).run(context -> {
            assertThat(context).hasNotFailed();
            var repository = context.getBean(DdcTenantIngressSnapshotRepository.class);
            var tx = context.getBean("phase2FixtureTransaction", TransactionTemplate.class);
            var tenants = new DdcTenantContextExecutor();
            var tenant = new DdcTenantContextDTO(101L, "7", "fixture:reader");
            var portal = Set.of("portal");
            assertThatThrownBy(() -> tenants.call(tenant, () -> repository.readPrimaryBatch("test", portal, List.of(), 1001)))
                    .hasMessage("TIANSHU_TENANT_INGRESS_PRIMARY_TRANSACTION_REQUIRED");
            var serving = tenants.call(tenant, () -> tx.execute(status -> repository.readPrimaryBatch("test", portal, List.of(), 1001)));
            assertThat(serving).containsExactly(material);

            assertThatThrownBy(() -> db.update("UPDATE ddc_tenant_ingress_snapshot_t0 SET material='{}' WHERE id=4"))
                    .hasMessageContaining("TENANT_INGRESS_SNAPSHOT_IMMUTABLE");
            assertThatThrownBy(() -> db.update("UPDATE ddc_tenant_ingress_binding_t0 SET revoked=true WHERE id=1"))
                    .hasMessageContaining("TENANT_INGRESS_BINDING_IMMUTABLE");
            assertThat(db.update("UPDATE ddc_tenant_ingress_binding_t0 SET revoked=true, fence=2 WHERE id=1")).isEqualTo(1);
            var revoked = tenants.call(tenant, () -> tx.execute(status ->
                    repository.readPrimaryBatch("test", portal, List.of(new KnownRevisionBO(HOST, 1)), 1001)));
            assertThat(revoked).singleElement().satisfies(entry -> {
                assertThat(entry.fence()).isEqualTo(2);
                assertThat(entry.revisionFence()).isEqualTo(1);
                assertThat(entry.revoked()).isTrue();
                assertThat(entry.material()).isEqualTo(material.material());
            });
            var largestKnown = LongStream.rangeClosed(1, 1_000)
                    .mapToObj(revision -> new KnownRevisionBO(HOST, revision)).toList();
            var bounded = tenants.call(tenant, () -> tx.execute(status ->
                    repository.readPrimaryBatch("test", portal, largestKnown, 1001)));
            assertThat(bounded).isEqualTo(revoked);

            String owner = DdcTenantIngressProperties.CONTROL_OWNER;
            String alternateOwner = "7202";
            var registry = new DdcTenantRegistry(new DdcTenantAdminProperties(List.of(
                    new DdcTenantBindingDTO(101L, owner, true),
                    new DdcTenantBindingDTO(102L, alternateOwner, true))));
            registry.initialize();
            var authority = new DdcTenantIngressLeaseService(repository, registry, tenants, tx, Clock.fixed(NOW, ZoneOffset.UTC),
                    MAPPER, CODEC, new DdcTenantIngressProperties("test", Map.of()));
            var known = new TenantIngressSnapshotKnownDTO(HOST, "1", material.digest(), "1");
            var request = new TenantIngressSnapshotLeaseRequestDTO(INSTANCE, List.of(known));
            insertBinding(db, 10, 101, "test", "fixture-other.stellar.k8s.internal.egon.top");
            insertOtherAppRevisions(db, 1, 1);
            assertOwnRevocation(authority, request);
            insertOtherAppRevisions(db, 2, 1001);
            assertOwnRevocation(authority, request);

            String prefix = "egon.cola.component.tianshu.tenant-ingress";
            var configured = new Binder(new MapConfigurationPropertySource(Map.of(
                    prefix + ".environment", "test",
                    prefix + ".control-owner-identity-tenant-id", alternateOwner)))
                    .bind(prefix, DdcTenantIngressProperties.class).get();
            var alternateAuthority = new DdcTenantIngressLeaseService(repository, registry, tenants, tx,
                    Clock.fixed(NOW, ZoneOffset.UTC), MAPPER, CODEC, configured);
            var newInstance = new TenantIngressSnapshotLeaseRequestDTO(INSTANCE, List.of());
            assertThat(alternateAuthority.resolve(newInstance, portal).entries()).singleElement().satisfies(entry -> {
                assertThat(entry.revision()).isEqualTo("2");
                assertThat(entry.state()).isEqualTo(TenantIngressSnapshotStateEnum.SERVING);
            });
            assertThatThrownBy(() -> alternateAuthority.resolve(request, portal))
                    .isInstanceOfSatisfying(DdcTenantIngressLeaseService.Rejected.class,
                            error -> assertThat(error.reason()).isEqualTo(DdcTenantIngressLeaseService.ReasonEnum.SCOPE_DENIED));
        });
    }

    private static void assertOwnRevocation(DdcTenantIngressLeaseService authority, TenantIngressSnapshotLeaseRequestDTO request) {
        assertThat(authority.resolve(request, Set.of("portal")).entries()).singleElement().satisfies(entry -> {
            assertThat(entry.host()).isEqualTo(HOST);
            assertThat(entry.revision()).isEqualTo("1");
            assertThat(entry.state()).isEqualTo(TenantIngressSnapshotStateEnum.REVOKED);
        });
    }

    private static void insertOtherAppRevisions(JdbcTemplate db, int first, int last) {
        String malformedOtherApp = "{\"apps\":[{\"appCode\":\"yuheng\"}],\"unexpected\":true}";
        db.update("""
                INSERT INTO ddc_tenant_ingress_snapshot_t0
                   (id,tenant_id,create_user_id,create_time,update_user_id,update_time,version,binding_id,revision,fence,digest,material,state)
                SELECT 10000 + revision,101,'fixture',CURRENT_TIMESTAMP,'fixture',CURRENT_TIMESTAMP,0,10,revision,1,
                       encode(sha256(convert_to(?, 'UTF8')), 'hex'), ?, 'SERVING'
                FROM generate_series(?, ?) AS releases(revision)
                """, malformedOtherApp, malformedOtherApp, first, last);
    }

    private static void applyManagedDdl(DriverManagerDataSource physical, String fingerprint) throws IOException {
        var resource = new ClassPathResource("db/egon-mp/repository-manifest.json");
        EgonColaDdlManifestBO complete;
        try (var input = resource.getInputStream()) {
            complete = MAPPER.readValue(input, EgonColaDdlManifestBO.class);
        }
        var phase2 = complete.scripts().stream()
                .filter(script -> DdcTenantIngressPersistenceGuard.SCHEMA_VERSION.equals(script.version()))
                .findFirst().orElseThrow();
        var manifest = new EgonColaDdlManifestBO("tianshu", List.of(phase2), phase2.version());
        try (var validators = Validation.buildDefaultValidatorFactory()) {
            var ddl = new EgonColaPostgreDdlRunner(new ValidationUtils(validators.getValidator()),
                    new PathMatchingResourcePatternResolver(), Clock.systemUTC(), Duration.ofSeconds(3), Duration.ofSeconds(20));
            var target = new EgonColaDdlTargetBO("tianshu_0", "public", EgonColaDdlTargetBO.RoleEnum.MASTER_DATA,
                    physical, manifest, fingerprint);
            assertThat(ddl.run(List.of(target))).hasSize(1);
            assertThat(ddl.run(List.of(target))).hasSize(1);
        }
    }

    private static void insertBinding(JdbcTemplate db, long id, long tenant, String environment, String host) {
        db.update("""
                INSERT INTO ddc_tenant_ingress_binding_t0
                   (id,tenant_id,create_user_id,create_time,update_user_id,update_time,version,environment,host,identity_tenant_id,fence,revoked)
                VALUES (?,?,'fixture',CURRENT_TIMESTAMP,'fixture',CURRENT_TIMESTAMP,0,?,?,7,1,false)
                """, id, tenant, environment, host);
    }

    private static void insertSnapshot(JdbcTemplate db, long id, long tenant, long binding, DdcTenantIngressLeaseRowBO material) {
        db.update("""
                INSERT INTO ddc_tenant_ingress_snapshot_t0
                   (id,tenant_id,create_user_id,create_time,update_user_id,update_time,version,binding_id,revision,fence,digest,material,state)
                VALUES (?,?,'fixture',CURRENT_TIMESTAMP,'fixture',CURRENT_TIMESTAMP,0,?,?,?,?,?,'SERVING')
                """, id, tenant, binding, material.revision(), material.fence(), material.digest(), material.material());
    }

    static ApplicationContextRunner runner(String url) {
        return new ApplicationContextRunner().withInitializer(context -> {
            try {
                new YamlPropertySourceLoader().load("tianshu-persistence", new ClassPathResource("egon-tianshu-persistence.yml"))
                        .forEach(context.getEnvironment().getPropertySources()::addLast);
            } catch (IOException invalid) {
                throw new IllegalStateException("Tianshu ingress persistence properties are unavailable", invalid);
            }
        }).withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class, EgonColaMybatisPlusAutoConfiguration.class,
                EgonColaShardingAutoConfiguration.class, MybatisPlusInnerInterceptorAutoConfiguration.class,
                MybatisPlusAutoConfiguration.class, DataSourceTransactionManagerAutoConfiguration.class, TransactionAutoConfiguration.class))
                .withUserConfiguration(MapperConfiguration.class, DdcTenantIngressSnapshotRepositoryImpl.class)
                .withBean("egonColaIdentifierGenerator", EgonColaIdentifierGenerator.class, () -> mock(EgonColaIdentifierGenerator.class))
                .withPropertyValues("TIANSHU_JDBC_URL=" + url, "TIANSHU_DB_USERNAME=phase2fixture", "TIANSHU_DB_PASSWORD=",
                        "mybatis-plus.mapper-locations=classpath*:mybatis/mapper/tianshu/*.xml");
    }

    @Configuration(proxyBeanMethods = false)
    @MapperScan(basePackageClasses = DdcTenantIngressSnapshotMapper.class, lazyInitialization = "true")
    static class MapperConfiguration {
        @Bean("phase2FixtureTransaction")
        TransactionTemplate transactions(@Qualifier("transactionManager") PlatformTransactionManager manager) {
            return new DdcTenantIngressConfiguration().authorityTransaction(manager);
        }
    }
}
