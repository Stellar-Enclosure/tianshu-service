package top.egon.cola.component.tianshu.admin.repository;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.common.mybatis.ddl.EgonColaDdlManifestBO;
import top.egon.cola.component.common.mybatis.ddl.EgonColaDdlTargetBO;
import top.egon.cola.component.common.mybatis.ddl.EgonColaPostgreDdlRunner;
import top.egon.cola.component.common.mybatis.model.EgonColaIdentifierGenerator;
import top.egon.cola.component.tianshu.admin.config.DdcDatabaseReadyValidator;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.KnownRevisionBO;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressDesiredConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressIntentConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressStepConverterImpl;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.AcceptDesiredCommand;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.ReserveIntentCommand;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcTenantIngressManagementRepositoryImpl;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.HOST;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.MAPPER;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.row;

class DdcTenantIngressManagementPersistenceTest {
    private static final DdcTenantContextDTO OWNER = new DdcTenantContextDTO(101L, "7", "fixture:operator");
    private static final DdcTenantContextDTO OTHER = new DdcTenantContextDTO(102L, "8", "fixture:other");
    private static final DdcTenantContextExecutor CONTEXTS = new DdcTenantContextExecutor();
    private static final long CONFIG = 10101;
    private static final String CODE = "fixture-a";
    private static final String ACCEPTED_MATERIAL = "{\"document\":{},\"origins\":{}}";
    private static final String RESULT = "{\"identityTenantId\":\"7\"}";
    private static final String REQUEST_DIGEST = "a".repeat(64);

    @Test
    @EnabledIfEnvironmentVariable(named = "TIANSHU_TENANT_INGRESS_PG_TEST", matches = "true")
    void permanentReservationsDesiredProgressAndPreparedSnapshotsUseOnePrimary() throws Exception {
        String url = Objects.requireNonNull(System.getenv("TIANSHU_TENANT_INGRESS_MANAGEMENT_PG_URL"));
        if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]{1,5}/tianshu_ingress_management")) {
            throw new IllegalArgumentException("A fresh, disposable loopback ingress management database is required");
        }
        var primary = new DriverManagerDataSource(url, "phase2fixture", "");
        var db = new JdbcTemplate(primary);
        assertThat(db.queryForObject("SELECT to_regclass('public.ddl_history') IS NULL AND NOT pg_is_in_recovery()",
                Boolean.class)).isTrue();
        var runner = DdcTenantIngressPersistenceTest.runner(url);
        var fingerprint = new AtomicReference<String>();
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            fingerprint.set(context.getBean("egonColaShardingRouteFingerprint", String.class));
        });
        try (var validators = Validation.buildDefaultValidatorFactory();
             var input = new ClassPathResource("db/egon-mp/repository-manifest.json").getInputStream()) {
            var manifest = MAPPER.readValue(input, EgonColaDdlManifestBO.class);
            var ddl = new EgonColaPostgreDdlRunner(new ValidationUtils(validators.getValidator()),
                    new PathMatchingResourcePatternResolver(), Clock.systemUTC(), Duration.ofSeconds(3), Duration.ofSeconds(20));
            var target = new EgonColaDdlTargetBO("tianshu_0", "public", EgonColaDdlTargetBO.RoleEnum.MASTER_DATA,
                    primary, manifest, fingerprint.get());
            assertThat(ddl.run(List.of(target))).hasSize(11);
            DdcDatabaseReadyValidator.validateTianshuSchema(primary, fingerprint.get(), manifest);
        }
        config(db, OWNER.tenantId(), CONFIG, "test");
        config(db, OWNER.tenantId(), 10102, "test");
        config(db, OTHER.tenantId(), 10201, "other");
        config(db, OWNER.tenantId(), 10103, "test");
        runner.withUserConfiguration(DdcTenantIngressManagementRepositoryImpl.class,
                DdcTenantIngressIntentConverterImpl.class, DdcTenantIngressDesiredConverterImpl.class,
                DdcTenantIngressStepConverterImpl.class).run(context -> {
            assertThat(context).hasNotFailed();
            var ids = new AtomicLong(100000);
            var identifierGenerator = context.getBean("egonColaIdentifierGenerator", EgonColaIdentifierGenerator.class);
            when(identifierGenerator.nextId(any())).thenAnswer(call -> ids.incrementAndGet());
            var store = context.getBean(DdcTenantIngressManagementRepository.class);
            var writes = new TransactionTemplate(context.getBean("transactionManager", PlatformTransactionManager.class));
            writes.setTimeout(20);
            var readPrimary = context.getBean("phase2FixtureTransaction", TransactionTemplate.class);
            var leases = context.getBean(DdcTenantIngressSnapshotRepository.class);
            verifyRollback(store, writes);
            verifyUniqueReservationCompetition(store, writes);
            verifyAdoptLegacyBinding(store, writes, db);
            verifyProgressAndFences(store, writes, readPrimary, leases, db);
        });
    }

    private static void verifyRollback(DdcTenantIngressManagementRepository store, TransactionTemplate writes) {
        var reservation = reservation("fixture-rollback", "test", "rollback", 1);
        assertThatThrownBy(() -> CONTEXTS.call(OWNER, () -> store.reserveIntent(reservation)))
                .hasMessage("TENANT_INGRESS_WRITE_TRANSACTION_REQUIRED");
        CONTEXTS.run(OWNER, () -> writes.executeWithoutResult(status -> {
            store.reserveIntent(reservation);
            store.acceptDesired(accepted(10102, 1, "rollback"));
            status.setRollbackOnly();
        }));
        assertThat(CONTEXTS.call(OWNER, () -> store.intents("test"))).isEmpty();
        assertThat(CONTEXTS.call(OWNER, () -> store.desired(10102, 1))).isEmpty();
    }

    private static void verifyUniqueReservationCompetition(DdcTenantIngressManagementRepository store, TransactionTemplate writes)
            throws Exception {
        var reserved = new CountDownLatch(1);
        var competing = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> within(OWNER, writes, () -> {
                var result = store.reserveIntent(reservation("fixture-race", "test", "race-first", 1));
                store.acceptDesired(accepted(10102, 1, "race-first"));
                reserved.countDown();
                await(competing);
                return result;
            }));
            var second = pool.submit(() -> within(OTHER, writes, () -> {
                await(reserved);
                store.acceptDesired(accepted(10201, 1, "race-second"));
                competing.countDown();
                return store.reserveIntent(reservation("fixture-race", "other", "race-second", 1));
            }));
            assertThat(first.get(10, TimeUnit.SECONDS).code()).isEqualTo("fixture-race");
            assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                    .hasRootCauseMessage(DdcTenantIngressManagementRepository.OWNERSHIP_CONFLICT);
        }
        assertThat(CONTEXTS.call(OTHER, () -> store.intents("other"))).isEmpty();
        assertThat(CONTEXTS.call(OTHER, () -> store.desired(10201, 1))).isEmpty();
    }

    private static void verifyAdoptLegacyBinding(DdcTenantIngressManagementRepository store, TransactionTemplate writes,
            JdbcTemplate db) {
        String host = "fixture-legacy.stellar.k8s.internal.egon.top";
        db.update("""
                INSERT INTO ddc_tenant_ingress_binding_t0
                    (id,tenant_id,create_user_id,create_time,update_user_id,update_time,version,
                     environment,host,identity_tenant_id,fence,revoked)
                VALUES (8000,101,'fixture',now(),'fixture',now(),0,'test',?,15,7,true)
                """, host);
        assertThatThrownBy(() -> within(OWNER, writes, () ->
                store.reserveIntent(reservation("fixture-legacy", "test", "legacy", 1))))
                .hasMessage(DdcTenantIngressManagementRepository.OWNERSHIP_CONFLICT);
        var adopted = within(OWNER, writes, () -> {
            var reserved = store.reserveIntent(new ReserveIntentCommand("test", "fixture-legacy", host,
                    "auth-" + host, "adopt", 15L, null, "legacy", 1, digest("{}"), "{}"));
            assertThat(reserved.identityTenantId()).isNull();
            assertThat(reserved.fence()).isEqualTo(7);
            assertThat(reserved.revoked()).isTrue();
            store.acceptDesired(accepted(10103, 1, "legacy"));
            assertThatThrownBy(() -> store.attachIdentity(reserved, 16))
                    .hasMessage(DdcTenantIngressManagementRepository.OWNERSHIP_CONFLICT);
            return store.attachIdentity(reserved, 15);
        });
        assertThat(adopted.identityTenantId()).isEqualTo(15);
    }

    private static void verifyProgressAndFences(DdcTenantIngressManagementRepository store, TransactionTemplate writes,
            TransactionTemplate readPrimary, DdcTenantIngressSnapshotRepository leases, JdbcTemplate db) {
        DdcTenantIngressDesiredBO accepted = within(OWNER, writes, () -> {
            var intent = store.reserveIntent(reservation(CODE, "test", "change-1", 1));
            var desired = store.acceptDesired(accepted(CONFIG, 1, "change-1"));
            assertThat(intent.identityTenantId()).isNull();
            var pending = store.advanceIntentFence(intent, false);
            assertThat(pending.fence()).isEqualTo(2);
            return desired;
        });
        assertThat(db.queryForObject("SELECT count(*) FROM ddc_tenant_ingress_binding_t0 WHERE host=?", Integer.class, HOST))
                .isZero();
        insertTask(db);
        var task = DdcPublishTaskBO.builder().id(9000L).configItemId(CONFIG).changeId("change-1").targetVersion(1L)
                .status("PUBLISHING").attemptCount(1).version(0L).build();
        var evidence = MAPPER.createObjectNode().put("schemaVersion", 1).put("kind", "TENANT_INGRESS");
        evidence.putArray("targets");
        var now = LocalDateTime.of(2026, 12, 2, 1, 0);
        DdcTenantIngressDesiredBO retried = within(OWNER, writes, () -> {
            var create = store.beginStep("change-1", CODE, "IDENTITY", REQUEST_DIGEST);
            var success = store.completeStep(create, RESULT);
            assertThat(store.beginStep("change-1", CODE, "IDENTITY", REQUEST_DIGEST)).isEqualTo(success);
            assertThatThrownBy(() -> store.failStep(create, "LATE_FAILURE"))
                    .hasMessage(DdcTenantIngressManagementRepository.STALE_WRITE);
            assertThatThrownBy(() -> store.beginStep("change-1", CODE, "IDENTITY", "b".repeat(64)))
                    .hasMessage(DdcTenantIngressManagementRepository.STEP_REQUEST_CONFLICT);
            var authorize = store.beginStep("change-1", CODE, "AUTHORIZATION", REQUEST_DIGEST);
            store.failStep(authorize, "TEMPORARY");
            var failed = store.changeDesiredState(accepted, "FAILED", 1);
            assertThat(store.updateTask(task, "SUCCESS", evidence, null, now)).isFalse();
            assertThat(store.updateTask(task, "FAILED", evidence, "AUTHORIZATION", now)).isTrue();
            var another = store.beginStep("change-1", CODE, "ANOTHER_RECEIPT", REQUEST_DIGEST);
            store.completeStep(another, "{}");
            assertThat(store.retryTask(task, now)).isFalse();
            assertThat(store.retryTask(task.setStatus("FAILED").setVersion(1L), now)).isTrue();
            var next = store.changeDesiredState(failed, "PUBLISHING", 2);
            var again = store.beginStep("change-1", CODE, "AUTHORIZATION", REQUEST_DIGEST);
            assertThat(again.version()).isEqualTo(2);
            store.completeStep(again, "{}");
            assertThat(store.steps("change-1")).hasSize(3).allSatisfy(step -> assertThat(step.state()).isEqualTo("SUCCEEDED"));
            return next;
        });
        assertThat(db.queryForObject("SELECT status || ':' || attempt_count FROM ddc_publish_task_t0 WHERE id=9000", String.class))
                .isEqualTo("PUBLISHING:2");
        assertThat(db.queryForObject("SELECT platform_evidence->>'phase' FROM ddc_publish_task_t0 WHERE id=9000", String.class))
                .isEqualTo("PROVISIONING");
        assertThatThrownBy(() -> db.update("UPDATE ddc_tenant_ingress_step_t0 SET result='{}',version=version+1 WHERE step='IDENTITY'"))
                .hasMessageContaining("TENANT_INGRESS_STEP_IMMUTABLE");
        assertThatThrownBy(() -> db.update("UPDATE ddc_tenant_ingress_desired_t0 SET material='{}' WHERE change_id='change-1'"))
                .hasMessageContaining("TENANT_INGRESS_DESIRED_IMMUTABLE");
        assertThatThrownBy(() -> db.update("DELETE FROM ddc_tenant_ingress_intent_t0 WHERE code=?", CODE))
                .hasMessageContaining("TENANT_INGRESS_INTENT_IMMUTABLE");
        var material = row(1, 2, 2, false);
        DdcTenantIngressIntentBO attached = within(OWNER, writes, () -> {
            var intent = store.lockIntents("test").stream().filter(entry -> entry.code().equals(CODE)).findFirst().orElseThrow();
            var bound = store.attachIdentity(intent, 7);
            store.sealSnapshot(bound, retried, material.material(), material.digest());
            store.sealSnapshot(bound, retried, material.material(), material.digest());
            return bound;
        });
        assertThat(CONTEXTS.call(OWNER, () -> store.retainedSnapshotCount("test"))).isEqualTo(1);
        assertThat(within(OWNER, readPrimary, () -> leases.readPrimaryBatch("test", Set.of("portal"), List.of(), 1001)))
                .singleElement().satisfies(entry -> {
                    assertThat(entry.state()).isEqualTo("PREPARED");
                    assertThat(entry.material()).isEqualTo(material.material());
                });
        assertThat(db.update("""
                INSERT INTO ddc_tenant_ingress_snapshot_t0
                    (id,tenant_id,create_user_id,create_time,update_user_id,update_time,version,
                     binding_id,revision,fence,digest,material,state)
                SELECT 200000 + r,101,'fixture',now(),'fixture',now(),0,b.id,r,b.fence - 1,?,'{}','REVOKED'
                FROM ddc_tenant_ingress_binding_t0 b CROSS JOIN generate_series(100,1098) AS r
                WHERE b.tenant_id=101 AND b.environment='test' AND b.host=?
                """, digest("{}"), HOST)).isEqualTo(999);
        within(OWNER, writes, () -> {
            store.sealSnapshot(attached, retried, material.material(), material.digest());
            return null;
        });
        var revoked = within(OWNER, writes, () -> store.advanceIntentFence(attached, true));
        assertThat(revoked.fence()).isEqualTo(3);
        var known = List.of(new KnownRevisionBO(HOST, 1));
        assertThat(within(OWNER, readPrimary, () -> leases.readPrimaryBatch("test", Set.of("portal"), known, 1001)))
                .singleElement().satisfies(entry -> {
                    assertThat(entry.revoked()).isTrue();
                    assertThat(entry.fence()).isEqualTo(3);
                    assertThat(entry.revisionFence()).isEqualTo(2);
                });
        var revived = within(OWNER, writes, () -> store.advanceIntentFence(revoked, false));
        assertThatThrownBy(() -> within(OWNER, writes, () -> {
            store.sealSnapshot(revived, retried, material.material(), material.digest());
            return null;
        })).hasMessage(DdcTenantIngressManagementRepository.STALE_WRITE);
        verifyNextHeadAndCapacity(store, writes, db, revived, retried);
    }

    private static void verifyNextHeadAndCapacity(DdcTenantIngressManagementRepository store, TransactionTemplate writes,
            JdbcTemplate db, DdcTenantIngressIntentBO revived, DdcTenantIngressDesiredBO older) {
        revision(db, OWNER.tenantId(), CONFIG, 2);
        db.update("UPDATE ddc_config_item_t0 SET published_version=2, current_version=2 WHERE id=?", CONFIG);
        var next = within(OWNER, writes, () -> {
            store.changeDesiredState(older, "SUPERSEDED", older.attempt());
            return store.acceptDesired(accepted(CONFIG, 2, "change-2"));
        });
        assertThatThrownBy(() -> within(OWNER, writes, () -> store.beginStep("change-1", CODE, "LATE", REQUEST_DIGEST)))
                .hasMessage(DdcTenantIngressManagementRepository.STALE_WRITE);
        var olderTask = DdcPublishTaskBO.builder().id(9000L).configItemId(CONFIG).changeId("change-1").targetVersion(1L)
                .status("PUBLISHING").attemptCount(2).version(2L).build();
        var evidence = MAPPER.createObjectNode().put("schemaVersion", 1).put("kind", "TENANT_INGRESS");
        evidence.putArray("targets");
        var now = LocalDateTime.of(2026, 12, 2, 1, 1);
        within(OWNER, writes, () -> {
            assertThat(store.updateTask(olderTask, "FAILED", evidence, "LATE", now)).isFalse();
            assertThat(store.updateTask(olderTask, "SUPERSEDED", evidence, null, now)).isTrue();
            return null;
        });
        var material = row(2, 4, 4, false);
        assertThatThrownBy(() -> within(OWNER, writes, () -> {
            store.sealSnapshot(revived, next, material.material(), material.digest());
            return null;
        })).hasMessage(DdcTenantIngressManagementRepository.SNAPSHOT_CAPACITY);
        assertThat(CONTEXTS.call(OWNER, () -> store.retainedSnapshotCount("test"))).isEqualTo(1000);
    }

    private static void config(JdbcTemplate db, long tenant, long id, String environment) {
        db.update("""
                INSERT INTO ddc_config_item_t0
                    (id,tenant_id,create_user_id,create_time,update_user_id,update_time,public_id,
                     app_code,env,namespace,config_key,value_type,current_version,created_at,updated_at,published_version,biz_code)
                VALUES (?,?, 'fixture',now(),'fixture',now(),?,'tenant-ingress',?,'platform-tenant-ingress',?,
                        'YAML',1,now(),now(),1,'xingyuan')
                """, id, tenant, Long.toString(id), environment, "application-" + id + ".yml");
        revision(db, tenant, id, 1);
    }

    private static void revision(JdbcTemplate db, long tenant, long config, long revision) {
        long id = config * 100 + revision;
        db.update("""
                INSERT INTO ddc_config_version_t0
                    (id,tenant_id,create_user_id,create_time,update_user_id,update_time,public_id,
                     config_id,app_code,env,namespace,config_key,config_revision,created_at,manifest_json)
                VALUES (?,?, 'fixture',now(),'fixture',now(),?,?,'tenant-ingress','test','platform-tenant-ingress',?,?,now(),
                        CAST('{"schemaVersion":"1"}' AS jsonb))
                """, id, tenant, Long.toString(id), config, "application-" + config + ".yml", revision);
    }

    private static void insertTask(JdbcTemplate db) {
        db.update("""
                INSERT INTO ddc_publish_task_t0
                    (id,tenant_id,create_user_id,create_time,update_user_id,update_time,public_id,change_id,config_id,
                     target_version,publish_mode,status,created_at,updated_at,attempt_count,platform_evidence)
                VALUES (9000,101,'fixture',now(),'fixture',now(),'9000','change-1',?,1,'ASYNC','PUBLISHING',now(),now(),1,
                        CAST('{"schemaVersion":1,"kind":"TENANT_INGRESS","targets":[]}' AS jsonb))
                """, CONFIG);
    }

    private static ReserveIntentCommand reservation(String code, String env, String changeId, long revision) {
        String host = code + ".stellar.k8s.internal.egon.top";
        return new ReserveIntentCommand(env, code, host, "auth-" + host, "create", null,
                "fixture:admin", changeId, revision, digest("{}"), "{}");
    }

    private static AcceptDesiredCommand accepted(long config, long revision, String changeId) {
        return new AcceptDesiredCommand(config, revision, changeId, ACCEPTED_MATERIAL, digest(ACCEPTED_MATERIAL));
    }

    private static String digest(String material) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static <T> T within(DdcTenantContextDTO owner, TransactionTemplate tx, Supplier<T> action) {
        return CONTEXTS.call(owner, () -> tx.execute(status -> action.get()));
    }

    private static void await(CountDownLatch task) {
        try {
            assertThat(task.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }
}
