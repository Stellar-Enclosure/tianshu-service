package top.egon.cola.component.tianshu.admin.persistence;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusInnerInterceptorAutoConfiguration;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.mybatis.spring.annotation.MapperScan;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.id.snowflake.SnowflakeIdGenerator;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusAutoConfiguration;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaShardingAutoConfiguration;
import top.egon.cola.component.common.mybatis.operationlog.EgonOperationLogAutoConfiguration;
import top.egon.cola.component.common.mybatis.operationlog.OperationLogContextDTO;
import top.egon.cola.component.outbox.autoconfigure.OutboxMybatisPlusAutoConfiguration;
import top.egon.cola.component.outbox.autoconfigure.OutboxStateMachineAutoConfiguration;
import top.egon.cola.component.outbox.autoconfigure.TransactionalOutboxAutoConfiguration;
import top.egon.cola.component.outbox.delivery.DeliveryContext;
import top.egon.cola.component.outbox.delivery.DeliveryResult;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcAdminOutboxDispatchConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcAdminProperties;
import top.egon.cola.component.tianshu.admin.config.DdcConfigDeliveryPersistenceConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcOutboxConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressRoutePublicationConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressSchemaConfiguration;
import top.egon.cola.component.tianshu.admin.dao.DdcConfigItemMapper;
import top.egon.cola.component.tianshu.admin.migration.DdcPersistenceMigrationCli;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcConfigItemConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcConfigVersionConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcNamespaceEnvAppBindingConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcPublishTaskConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressDesiredConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressIntentConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressStepConverterImpl;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigRollbackRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcPublishRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.*;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.outbox.DdcOperationLogOutboxAdapter;
import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.AcceptDesiredCommand;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.ReserveIntentCommand;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcConfigItemRepositoryImpl;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcConfigVersionRepositoryImpl;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcNamespaceEnvAppBindingRepositoryImpl;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcPublishTaskRepositoryImpl;
import top.egon.cola.component.tianshu.admin.repository.DdcPublishTaskRepository;
import top.egon.cola.component.tianshu.admin.model.vo.DdcPublishTaskResult;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcTenantIngressManagementRepositoryImpl;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcTenantIngressSnapshotRepositoryImpl;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantAdminProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantBindingDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.component.tianshu.admin.service.config.DdcConfigService;
import top.egon.cola.component.tianshu.admin.service.config.DdcTenantIngressLeaseService;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressAcceptedMaterialReader;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressDocumentValidator;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressGateEvidenceValidator;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressMaterialFactory;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressOwnerReceiptCodec;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisionCommandFactory;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisioningClient;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisioningService;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressTaskProjection;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressPublicationService;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressRoutePublicationService;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressRoutePublicationTest;
import top.egon.cola.component.tianshu.admin.service.notification.DdcTenantIngressDeliveryHandler;
import top.egon.cola.component.tianshu.admin.service.publish.DdcConfigManifestFactory;
import top.egon.cola.component.tianshu.admin.service.publish.PublishFailureRecorder;
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.SystemAuthorizationSnapshot;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3AuthenticationToken;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;
import top.egon.cola.platform.tianquan.shoubing.contract.AuthenticationContext;
import top.egon.cola.platform.tianquan.shoubing.contract.IdentityPrincipal;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotKnownDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseRequestDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseResponseDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotStateEnum;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent.CHANNEL;

@EnabledIfEnvironmentVariable(named = "TIANSHU_TENANT_INGRESS_WORKFLOW_PG_TEST", matches = "true")
class DdcTenantIngressWorkflowPersistenceIT {
    private static final String ENV = "test";
    private static final String OWNER = DdcTenantIngressProperties.CONTROL_OWNER;
    private static final String SUFFIX = "stellar.k8s.internal.egon.top";
    private static final String OPERATOR = "fixture-operator";
    private static final String ADMIN = "fixture-admin";
    private static final long DATA_TENANT = 4101L;
    private static final long FOREIGN_TENANT = 4102L;
    private static final long CONFIG_ID = 410101L;
    private static final long FOREIGN_CONFIG_ID = 410201L;
    private static final String CONFIG_PUBLIC_ID = "910001";
    private static final String AUDIT = DdcOperationLogOutboxAdapter.CHANNEL;
    private static final String OUTBOX = "egon_outbox.egon_cola_outbox_message";
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();
    private static final TenantIngressMaterialCodec CODEC = new TenantIngressMaterialCodec(JSON);
    private static final Instant OCCURRED = Instant.parse("2026-12-02T10:00:00Z");
    private static final String POLICY_PROFILE = "b7a9fb1978b0e44ff424a879c69cfb596dc726b41b54259532bcb0d0f800eadd";
    private static final List<String> CATALOG_APPS = List.of("portal", "tianquan-jianshen", "tianshu", "yuheng");
    private static final Clock CLOCK = Clock.fixed(OCCURRED, ZoneOffset.UTC);
    private static final DdcTenantContextDTO USER = new DdcTenantContextDTO(DATA_TENANT, OWNER, "user:" + OPERATOR);
    private static final DdcTenantContextDTO FOREIGN = new DdcTenantContextDTO(FOREIGN_TENANT, "4202", "user:fixture-foreign");
    private static final Set<String> PERMISSIONS = Set.of(DdcPermissionCodes.TENANT_INGRESS_READ,
            DdcPermissionCodes.TENANT_INGRESS_WRITE, DdcPermissionCodes.TENANT_INGRESS_PUBLISH);
    private static final List<String> TABLES = List.of("public.ddc_config_item_t0", "public.ddc_config_version_t0",
            "public.ddc_publish_task_t0", "public.ddc_tenant_ingress_desired_t0", "public.ddc_tenant_ingress_intent_t0",
            "public.ddc_tenant_ingress_step_t0", "public.ddc_tenant_ingress_binding_t0",
            "public.ddc_tenant_ingress_snapshot_t0", "public.ddc_operation_log_t0", OUTBOX);

    @TempDir Path scratch;

    @Test
    void omittedAcceptedCodeAndUnauthorizedCallerCauseNoDatabaseOrOwnerEffects() throws Exception {
        withWorkflow(flow -> {
            var alpha = tenant("alpha", true);
            flow.publish("101", 1, alpha, tenant("bravo", true));
            flow.publish("102", 2, alpha, tenant("bravo", false));
            var original = flow.rows();
            var calls = flow.owner.calls();
            assertThat(calls).extracting(OwnerCallBO::action).containsOnly("VALIDATE");
            assertThatThrownBy(() -> flow.publish("103", 3, alpha))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> {
                        assertThat(failure.status()).isEqualTo(409);
                        assertThat(failure.code()).isEqualTo("TENANT_INGRESS_EXPLICIT_DISABLE_REQUIRED");
                    });
            assertThatThrownBy(() -> flow.asOperator(Set.of(DdcPermissionCodes.PUBLISH),
                    () -> flow.publication().publish(request("104", 3, alpha, tenant("bravo", false)), USER.actor())))
                    .isInstanceOf(DdcTenantIngressAccessPolicy.Forbidden.class);
            assertThat(flow.rows()).isEqualTo(original);
            assertThat(flow.owner.calls()).isEqualTo(calls);
        });
    }

    @Test
    void aPhysicalOutboxFailureRollsBackTheEntireAcceptanceIncludingEarlierEnqueues() throws Exception {
        withWorkflow(flow -> {
            var alpha = tenant("alpha", true);
            var bravo = tenant("bravo", true);
            var initial = flow.rows();
            flow.db.execute("CREATE SEQUENCE public.ingress_fixture_insert_witness");
            flow.db.execute("""
                    ALTER TABLE egon_outbox.egon_cola_outbox_message ADD CONSTRAINT fixture_reject_second_event CHECK (
                        CASE WHEN channel = 'tianshu.tenant-ingress.v1' AND destination = 'test/alpha'
                            THEN nextval('public.ingress_fixture_insert_witness') > 0
                             WHEN channel = 'tianshu.tenant-ingress.v1' AND destination = 'test/bravo'
                            THEN nextval('public.ingress_fixture_insert_witness') < 0
                             ELSE true END
                    ) NOT VALID
                    """);
            try {
                assertThatThrownBy(() -> flow.publish("201", 1, alpha, bravo))
                        .isInstanceOfSatisfying(DdcTenantIngressException.class,
                                failure -> assertThat(failure.status()).isEqualTo(503));
                assertThat(flow.number("SELECT last_value FROM public.ingress_fixture_insert_witness")).isEqualTo(2);
                assertThat(flow.rows()).isEqualTo(initial);
                assertThat(flow.owner.calls()).extracting(OwnerCallBO::action).containsOnly("VALIDATE");
            } finally {
                flow.db.execute("ALTER TABLE " + OUTBOX + " DROP CONSTRAINT fixture_reject_second_event");
                flow.db.execute("DROP SEQUENCE public.ingress_fixture_insert_witness");
            }
            flow.publish("201", 1, alpha, bravo);
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_desired_t0")).isEqualTo(1);
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_intent_t0")).isEqualTo(2);
            assertThat(flow.number("SELECT count(*) FROM " + OUTBOX + " WHERE channel = ?", AUDIT)).isEqualTo(1);
            assertThat(flow.number("SELECT count(*) FROM " + OUTBOX + " WHERE channel = ?", CHANNEL)).isEqualTo(2);
            assertThat(flow.publishedRevision()).isEqualTo(2);
            assertThat(flow.db.queryForObject("SELECT jsonb_typeof(manifest_json -> 'schemaVersion') "
                    + "FROM public.ddc_config_version_t0 WHERE config_revision = 2", String.class)).isEqualTo("string");
            assertThat(flow.db.queryForObject("SELECT jsonb_typeof(material::jsonb -> 'schemaVersion') "
                    + "FROM public.ddc_tenant_ingress_desired_t0 WHERE change_id = '201'", String.class)).isEqualTo("number");
            var event = flow.event("201", 1, "alpha");
            assertThat(event.channel()).isEqualTo(CHANNEL);
            assertThat(event.destination()).isEqualTo("test/alpha");
            assertThat(event.headers()).containsEntry("tenantId", Long.toString(DATA_TENANT)).containsEntry("eventType", CHANNEL);
            assertThat(read(event.payload())).isEqualTo(JSON.valueToTree(new DdcTenantIngressChangedEvent(
                    event.messageId(), 1, ENV, "alpha", "2", OCCURRED)));
        });
    }

    @Test
    void catalogReleaseEnqueuesBothCodesAtomicallyAndRejectsOriginalEvents() throws Exception {
        withWorkflow(true, flow -> {
            String change = "504";
            flow.publish(change, 1, new TenantInputBO("test1", "Test 1", true, CATALOG_APPS),
                    new TenantInputBO("test2", "Test 2", true, CATALOG_APPS));
            flow.deliver(change, 1, "test1");
            assertThat(flow.taskState(change)).isEqualTo("PUBLISHING");
            var incomplete = flow.rows();
            assertThatThrownBy(() -> flow.asOperator(PERMISSIONS, () -> flow.publication().retry(change, USER.actor())))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> assertThat(failure.status()).isEqualTo(409));
            assertThat(flow.rows()).isEqualTo(incomplete);
            flow.deliver(change, 1, "test2");
            assertThat(flow.taskState(change)).isEqualTo("PUBLISHING");
            assertThat(flow.desired(change)).isEqualTo("PUBLISHING");
            assertThat(flow.db.queryForObject("SELECT platform_evidence->>'phase' FROM public.ddc_publish_task_t0 WHERE change_id=?",
                    String.class, change)).isEqualTo("WAITING_CATALOG");
            var projection = flow.asOperator(PERMISSIONS, () -> {
                var task = flow.context.getBean(DdcPublishTaskRepository.class).findByChangeId(change).orElseThrow();
                return flow.context.getBean(DdcTenantIngressTaskProjection.class).project(task, USER, new DdcPublishTaskResult());
            });
            assertThat(projection.getReasonCode()).isEqualTo("TENANT_INGRESS_WAITING_CATALOG");
            assertThat(projection.getTargets()).extracting(DdcPublishTaskResult.TargetResult::getReasonCode)
                    .containsExactly("TENANT_INGRESS_WAITING_CATALOG", "TENANT_INGRESS_WAITING_CATALOG");
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_step_t0 WHERE step='CATALOG_GATE' AND state='PENDING'"))
                    .isEqualTo(2);
            assertThat(flow.owner.executed()).extracting(OwnerCallBO::action).containsExactly("IDENTITY", "CLIENTS", "IDENTITY", "CLIENTS");
            assertThat(flow.snapshotState("test1", 2)).isNull();
            assertThat(flow.snapshotState("test2", 2)).isNull();
            var waiting = flow.rows();
            assertThatThrownBy(() -> flow.asOperator(Set.of(DdcPermissionCodes.TENANT_INGRESS_READ),
                    () -> flow.publication().retry(change, USER.actor())))
                    .isInstanceOf(DdcTenantIngressAccessPolicy.Forbidden.class);
            assertThat(flow.rows()).isEqualTo(waiting);

            String first = DdcTenantIngressChangedEvent.catalogContinuationId(DATA_TENANT, change, 2, 1, "test1");
            String second = DdcTenantIngressChangedEvent.catalogContinuationId(DATA_TENANT, change, 2, 1, "test2");
            flow.withRejectedOutboxMessage(second, () -> {
                assertThatThrownBy(() -> flow.asOperator(PERMISSIONS, () -> flow.publication().retry(change, USER.actor())))
                        .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> assertThat(failure.status()).isEqualTo(503));
                assertThat(flow.rows()).isEqualTo(waiting);
            });
            var receipt = flow.asOperator(PERMISSIONS, () -> flow.publication().retry(change, USER.actor()));
            assertThat(receipt.getChangeId()).isEqualTo(change);
            assertThat(receipt.getAttemptCount()).isEqualTo(1);
            assertThat(receipt.getStatus()).isEqualTo("PUBLISHING");
            assertThat(flow.publishedRevision()).isEqualTo(2);
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_step_t0 WHERE step='CATALOG_GATE' AND state='SUCCEEDED'"))
                    .isEqualTo(2);
            assertThat(flow.ingressEvents()).isEqualTo(4);
            var released = flow.rows();
            flow.asOperator(PERMISSIONS, () -> flow.publication().retry(change, USER.actor()));
            flow.deliver(change, 1, "test1");
            flow.deliver(change, 1, "test2");
            assertThat(flow.rows()).isEqualTo(released);
            assertThat(flow.tryDeliver(flow.event(first)).kind()).isEqualTo(DeliveryResult.Kind.SUCCESS);
            assertThat(flow.tryDeliver(flow.event(second)).kind()).isEqualTo(DeliveryResult.Kind.SUCCESS);
            assertThat(flow.snapshotState("test1", 2)).isEqualTo("PREPARED");
            assertThat(flow.snapshotState("test2", 2)).isEqualTo("PREPARED");
            assertThat(flow.owner.executed()).extracting(OwnerCallBO::action)
                    .containsExactly("IDENTITY", "CLIENTS", "IDENTITY", "CLIENTS", "AUTHORIZATION", "AUTHORIZATION");
        });
    }

    @Test
    void disablingOneCatalogPilotLeavesOnlyTheOtherEligibleToContinue() throws Exception {
        withWorkflow(true, flow -> {
            var test1 = new TenantInputBO("test1", "Test 1", true, CATALOG_APPS);
            var test2 = new TenantInputBO("test2", "Test 2", true, CATALOG_APPS);
            flow.publish("505", 1, test1, test2);
            flow.deliver("505", 1, "test1");
            flow.deliver("505", 1, "test2");
            flow.asOperator(PERMISSIONS, () -> flow.publication().retry("505", USER.actor()));
            for (String code : List.of("test1", "test2")) {
                String continuation = DdcTenantIngressChangedEvent.catalogContinuationId(DATA_TENANT, "505", 2, 1, code);
                assertThat(flow.tryDeliver(flow.event(continuation)).kind()).isEqualTo(DeliveryResult.Kind.SUCCESS);
                assertThat(flow.snapshotState(code, 2)).isEqualTo("PREPARED");
            }
            long test1Fence = flow.fence("test1");
            long test2Identity = flow.identity("test2");
            flow.publish("506", 2, new TenantInputBO("test1", "Test 1", false, CATALOG_APPS), test2);
            flow.deliver("506", 1, "test1");
            flow.deliver("506", 1, "test2");
            assertThat(flow.fence("test1")).isGreaterThan(test1Fence);
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_step_t0 WHERE change_id='506' "
                    + "AND code='test1' AND step='DISABLED_LOCAL' AND state='SUCCEEDED'")).isOne();
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_step_t0 WHERE change_id='506' "
                    + "AND code='test2' AND step='CATALOG_GATE' AND state='PENDING'")).isOne();
            int originalEvents = flow.ingressEvents();
            var released = flow.asOperator(PERMISSIONS, () -> flow.publication().retry("506", USER.actor()));
            assertThat(released.getAttemptCount()).isOne();
            assertThat(flow.ingressEvents()).isEqualTo(originalEvents + 1);
            String continuation = DdcTenantIngressChangedEvent.catalogContinuationId(DATA_TENANT, "506", 3, 1, "test2");
            assertThat(flow.tryDeliver(flow.event(continuation)).kind()).isEqualTo(DeliveryResult.Kind.SUCCESS);
            assertThat(flow.snapshotState("test1", 3)).isNull();
            assertThat(flow.snapshotState("test2", 3)).isEqualTo("PREPARED");
            assertThat(flow.identity("test2")).isEqualTo(test2Identity);
            assertThat(flow.owner.executed().stream().filter(call -> "506".equals(call.command().changeId())))
                    .extracting(call -> call.command().bindingCode()).containsOnly("test2");
        });
    }

    @Test
    void explicitDisableRevokesOldLeaseAndRollbackRequiresAHigherPublication() throws Exception {
        withWorkflow(flow -> {
            var active = tenant("alpha", true);
            flow.publish("301", 1, active);
            flow.deliver("301", 1, "alpha");
            assertThat(flow.snapshotState("alpha", 2)).isEqualTo("PREPARED");
            assertThat(flow.taskState("301")).isEqualTo("PUBLISHING");
            long establishedIdentity = flow.identity("alpha");
            long establishedFence = flow.fence("alpha");
            // Model an already live Phase 2 entry. Phase 3 only writes PREPARED.
            assertThat(flow.db.update("UPDATE public.ddc_tenant_ingress_snapshot_t0 SET state = 'SERVING' WHERE revision = 2"))
                    .isEqualTo(1);
            var old = flow.lease(List.of()).entries().getFirst();
            assertThat(old.state()).isEqualTo(TenantIngressSnapshotStateEnum.SERVING);
            var known = new TenantIngressSnapshotKnownDTO(old.host(), old.revision(), old.digest(), old.fence());
            var beforeDisableCalls = flow.owner.executed();
            flow.publish("302", 2, tenant("alpha", false));
            assertThat(flow.identity("alpha")).isEqualTo(establishedIdentity);
            assertThat(flow.fence("alpha")).isGreaterThan(establishedFence);
            var revoked = flow.lease(List.of(known)).entries().getFirst();
            assertThat(revoked.state()).isEqualTo(TenantIngressSnapshotStateEnum.REVOKED);
            assertThat(Long.parseLong(revoked.fence())).isEqualTo(flow.fence("alpha"));
            flow.deliver("302", 1, "alpha");
            assertThat(flow.owner.executed()).isEqualTo(beforeDisableCalls);
            assertThat(flow.publishedRevision()).isEqualTo(3);
            int priorEvents = flow.ingressEvents();
            long revokedFence = flow.fence("alpha");
            var rollback = new DdcConfigRollbackRequest();
            rollback.setConfigId(CONFIG_PUBLIC_ID);
            rollback.setVersion(2L);
            rollback.setReason("T08 restore prior YAML");
            var draft = flow.asOperator(PERMISSIONS, () -> flow.context.getBean(DdcConfigService.class).rollback(rollback, USER.actor()));
            assertThat(draft.getCurrentVersion()).isEqualTo(4L);
            assertThat(flow.publishedRevision()).isEqualTo(3);
            assertThat(flow.fence("alpha")).isEqualTo(revokedFence);
            assertThat(flow.ingressEvents()).isEqualTo(priorEvents);
            flow.publish("303", 4, active);
            flow.deliver("303", 1, "alpha");
            assertThat(flow.publishedRevision()).isEqualTo(5);
            assertThat(flow.fence("alpha")).isGreaterThan(revokedFence);
            assertThat(flow.snapshotState("alpha", 5)).isEqualTo("PREPARED");
            assertThat(flow.identity("alpha")).isEqualTo(establishedIdentity);
            assertThat(flow.lease(List.of(known)).entries()).filteredOn(entry -> entry.revision().equals("2")).hasSize(1)
                    .allSatisfy(entry -> assertThat(entry.state()).isEqualTo(TenantIngressSnapshotStateEnum.REVOKED));
        });
    }

    @Test
    void retainedRevocationsReserveFeedCapacityAcrossPublicationAndReplay() throws Exception {
        withWorkflow(flow -> {
            var active = tenant("alpha", true);
            flow.publish("311", 1, active);
            flow.deliver("311", 1, "alpha");
            assertThat(flow.snapshotState("alpha", 2)).isEqualTo("PREPARED");
            assertThat(flow.db.update("""
                    INSERT INTO public.ddc_tenant_ingress_snapshot_t0
                        (id,tenant_id,create_user_id,create_time,update_user_id,update_time,version,
                         binding_id,revision,fence,digest,material,state)
                    SELECT 2000000 + revision,b.tenant_id,'fixture',now(),'fixture',now(),0,
                           b.id,revision,b.fence,?,'{}','REVOKED'
                    FROM public.ddc_tenant_ingress_binding_t0 b CROSS JOIN generate_series(100,1098) AS revision
                    WHERE b.tenant_id=? AND b.environment=? AND b.host=?
                    """, CODEC.digest(JSON.createObjectNode()), DATA_TENANT, ENV, "alpha." + SUFFIX)).isEqualTo(999);

            var full = flow.rows();
            flow.publish("311", 1, active);
            assertThat(flow.rows()).isEqualTo(full);
            flow.publish("312", 2, tenant("alpha", false));
            flow.deliver("312", 1, "alpha");
            assertThat(flow.publishedRevision()).isEqualTo(3);
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_snapshot_t0 WHERE tenant_id=?",
                    DATA_TENANT)).isEqualTo(1000);
            assertThat(flow.lease(List.of()).entries()).isEmpty();

            var revoked = flow.rows();
            var ownerWrites = flow.owner.executed();
            assertThatThrownBy(() -> flow.publish("313", 3, active))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> {
                        assertThat(failure.status()).isEqualTo(409);
                        assertThat(failure.code()).isEqualTo(DdcTenantIngressManagementRepository.SNAPSHOT_CAPACITY);
                    });
            assertThat(flow.rows()).isEqualTo(revoked);
            assertThat(flow.owner.executed()).isEqualTo(ownerWrites);
        });
    }

    @Test
    void aForeignPermanentReservationCannotBeClaimedThroughTheWriter() throws Exception {
        withWorkflow(flow -> {
            flow.reserveForForeignOwner("alpha");
            var before = flow.rows();
            assertThatThrownBy(() -> flow.publish("401", 1, tenant("alpha", true)))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> {
                        assertThat(failure.status()).isEqualTo(409);
                        assertThat(failure.code()).isEqualTo(DdcTenantIngressManagementRepository.OWNERSHIP_CONFLICT);
                    });
            assertThat(flow.rows()).isEqualTo(before);
            assertThat(flow.owner.executed()).isEmpty();
        });
    }

    @Test
    void partialOwnerFailureKeepsGoodReceiptsAndRetryRejectsTheOlderAttempt() throws Exception {
        withWorkflow(flow -> {
            flow.owner.failAuthorizationFor = "bravo";
            flow.publish("501", 1, tenant("alpha", true), tenant("bravo", true));
            flow.deliver("501", 1, "alpha");
            flow.deliver("501", 1, "bravo");
            assertThat(flow.taskState("501")).isEqualTo("FAILED");
            assertThat(flow.desired("501")).isEqualTo("FAILED");
            assertThat(flow.snapshotState("alpha", 2)).isEqualTo("PREPARED");
            assertThat(flow.snapshotState("bravo", 2)).isNull();
            long bravoId = flow.identity("bravo");
            var previousGood = flow.successfulReceipts("501");
            assertThat(previousGood).isNotEmpty();
            flow.owner.failAuthorizationFor = null;
            var failedAttempt = flow.rows();
            String secondAttemptBravo = DdcTenantIngressChangedEvent.eventId(DATA_TENANT, "501", 2, "bravo");
            flow.withRejectedOutboxMessage(secondAttemptBravo, () -> {
                assertThatThrownBy(() -> flow.asOperator(PERMISSIONS, () -> flow.publication().retry("501", USER.actor())))
                        .isInstanceOfSatisfying(DdcTenantIngressException.class,
                                failure -> assertThat(failure.status()).isEqualTo(503));
                assertThat(flow.rows()).isEqualTo(failedAttempt);
            });
            flow.asOperator(PERMISSIONS, () -> flow.publication().retry("501", USER.actor()));
            assertThat(flow.number("SELECT attempt FROM public.ddc_tenant_ingress_desired_t0 WHERE change_id = '501'")).isEqualTo(2);
            var callsBeforeStale = flow.owner.executed();
            var rowsBeforeStale = flow.rows();
            flow.deliver("501", 1, "bravo");
            assertThat(flow.rows()).isEqualTo(rowsBeforeStale);
            assertThat(flow.owner.executed()).isEqualTo(callsBeforeStale);
            flow.deliver("501", 2, "alpha");
            flow.deliver("501", 2, "bravo");
            assertThat(flow.successfulReceipts("501")).containsAll(previousGood);
            assertThat(flow.owner.executed().stream().skip(callsBeforeStale.size()))
                    .extracting(OwnerCallBO::action).containsExactly("AUTHORIZATION");
            assertThat(flow.identity("bravo")).isEqualTo(bravoId);
            assertThat(flow.taskState("501")).isEqualTo("PUBLISHING");
            assertThat(flow.snapshotState("bravo", 2)).isEqualTo("PREPARED");
        });
    }

    @Test
    void currentWorkRecoversFrozenOriginAndRejectsInFlightStaleCallback() throws Exception {
        withWorkflow(flow -> {
            flow.publish("601", 1, tenant("alpha", true));
            var prior = new TenantInputBO("alpha", "Changed display", true, List.of("portal", "tianshu"));
            flow.publish("602", 2, prior);
            assertThat(flow.taskState("601")).isEqualTo("SUPERSEDED");
            var beforeStale = flow.rows();
            flow.deliver("601", 1, "alpha");
            assertThat(flow.rows()).isEqualTo(beforeStale);
            assertThat(flow.owner.executed()).isEmpty();

            var gate = new PendingOwnerBO("602", "CLIENTS", new CountDownLatch(1), new CountDownLatch(1));
            flow.owner.pending = gate;
            try (var runners = Executors.newVirtualThreadPerTaskExecutor()) {
                var stale = runners.submit(() -> flow.deliver("602", 1, "alpha"));
                try {
                    await(gate.entered());
                    assertThat(flow.owner.executed()).filteredOn(call -> call.action().equals("IDENTITY"))
                            .extracting(OwnerCallBO::command).satisfiesExactly(origin -> {
                                assertThat(origin.changeId()).isEqualTo("601");
                                assertThat(origin.name()).isEqualTo("alpha");
                                assertThat(origin.applications()).containsExactly("portal");
                            }, rebound -> {
                                assertThat(rebound.changeId()).isEqualTo("602");
                                assertThat(rebound.originChangeId()).isEqualTo("601");
                                assertThat(rebound.applications()).containsExactly("portal", "tianshu");
                            });
                    flow.publish("603", 3, tenant("alpha", false));
                } finally {
                    gate.release().countDown();
                }
                assertThat(stale.get(20, TimeUnit.SECONDS).kind()).isEqualTo(DeliveryResult.Kind.SUCCESS);
            } catch (Exception failure) {
                throw new AssertionError("Incomplete bounded stale callback scenario", failure);
            }
            assertThat(flow.publishedRevision()).isEqualTo(4);
            assertThat(flow.taskState("602")).isEqualTo("SUPERSEDED");
            assertThat(flow.snapshotState("alpha", 3)).isNull();
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_step_t0 "
                    + "WHERE change_id = '602' AND step = 'CLIENTS' AND state = 'SUCCEEDED'")).isZero();
            flow.deliver("603", 1, "alpha");
            assertThat(flow.taskState("603")).isEqualTo("PUBLISHING");
        });
    }

    @Test
    void preparedWakeupSharesSnapshotAndReadyTransactionAndReplaysOnce() throws Exception {
        withWorkflow(flow -> {
            flow.publish("701", 1, tenant("alpha", true));
            String id = DdcTenantIngressProvisioningService.preparedEventId(DATA_TENANT, "701", 1, "alpha");
            flow.withRejectedOutboxMessage(id, () -> {
                assertThat(flow.tryDeliver(flow.event("701", 1, "alpha")).kind()).isEqualTo(DeliveryResult.Kind.RETRYABLE_FAILURE);
                assertThat(flow.ingressEvents()).isEqualTo(1);
                assertThat(flow.snapshotState("alpha", 2)).isNull();
                assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_step_t0 WHERE change_id='701' AND step='READY'"))
                        .isZero();
                assertThat(flow.successfulReceipts("701")).hasSize(3);
                assertThat(flow.taskState("701")).isEqualTo("PUBLISHING");
            });
            var successfulOwnerCalls = flow.owner.executed();
            flow.deliver("701", 1, "alpha");
            assertThat(flow.snapshotState("alpha", 2)).isEqualTo("PREPARED");
            assertThat(flow.successfulReceipts("701")).hasSize(4);
            assertThat(flow.ingressEvents()).isEqualTo(2);
            var prepared = flow.event(id);
            assertThat(prepared.channel()).isEqualTo(CHANNEL);
            assertThat(prepared.destination()).isEqualTo("test/alpha");
            assertThat(read(prepared.payload())).isEqualTo(JSON.valueToTree(
                    new DdcTenantIngressChangedEvent(id, 1, ENV, "alpha", "2", OCCURRED)));
            assertThat(flow.tryDeliver(prepared).kind()).isEqualTo(DeliveryResult.Kind.SUCCESS);
            flow.deliver("701", 1, "alpha");
            assertThat(flow.ingressEvents()).isEqualTo(2);
            assertThat(flow.owner.executed()).isEqualTo(successfulOwnerCalls);
        });
    }

    @Test
    void currentTwoTenantGateIsAtomicAndARepairUsesTheSameRevisionAndPermanentIdentities() throws Exception {
        withWorkflow(flow -> {
            assertThat(flow.routeHead().targets()).isEmpty();
            flow.publish("801", 1, tenant("alpha", true), tenant("bravo", true));
            flow.deliver("801", 1, "alpha");
            flow.deliver("801", 1, "bravo");
            var head = flow.routeHead();
            assertThat(head.targets()).hasSize(2);
            assertThat(head.targets()).allSatisfy(target -> assertThat(target.snapshot().state()).isEqualTo("PREPARED"));
            var report = fullReport(head, ActionEnum.FINALIZE);
            var before = flow.rows();
            var incomplete = new ReportCommand(UUID.randomUUID().toString(), report.changeId(), report.revision(),
                    report.attempt(), report.observedAt(), report.action(), List.of(report.targets().getFirst()), null);
            assertThatThrownBy(() -> flow.report(incomplete)).isInstanceOfSatisfying(DdcTenantIngressException.class,
                    failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_REPORT_STALE"));
            assertThat(flow.rows()).isEqualTo(before);
            long bravoBinding = flow.number("SELECT id FROM public.ddc_tenant_ingress_binding_t0 WHERE host=?", "bravo." + SUFFIX);
            flow.db.execute("ALTER TABLE public.ddc_tenant_ingress_snapshot_t0 ADD CONSTRAINT reject_second_promotion "
                    + "CHECK (state <> 'SERVING' OR binding_id <> " + bravoBinding + ") NOT VALID");
            try {
                assertThatThrownBy(() -> flow.report(report)).isInstanceOf(DdcTenantIngressException.class);
                assertThat(flow.rows()).isEqualTo(before);
            } finally {
                flow.db.execute("ALTER TABLE public.ddc_tenant_ingress_snapshot_t0 DROP CONSTRAINT reject_second_promotion");
            }
            assertThat(flow.report(report).state()).isEqualTo("SUCCESS");
            assertThat(flow.desired("801")).isEqualTo("SUCCESS");
            assertThat(flow.taskState("801")).isEqualTo("SUCCESS");
            assertThat(flow.report(report).state()).isEqualTo("SUCCESS");
            assertThat(flow.routeHead().targets()).allSatisfy(target -> assertThat(target.snapshot().state()).isEqualTo("SERVING"));
            assertThat(flow.number("SELECT count(*) FROM public.ddc_tenant_ingress_step_t0 WHERE step='ROUTE_GATE_1'")).isEqualTo(2);
            var identity = flow.identity("alpha");
            var ownerCalls = flow.owner.executed();
            Instant now = Instant.now();
            var first = head.targets().getFirst();
            var other = head.targets().getLast();
            var drift = new ReportCommand(UUID.randomUUID().toString(), head.changeId(), head.revision(), head.attempt(),
                    now, ActionEnum.OBSERVE, List.of(new TargetReportDTO(first.code(), first.host(), first.fence(),
                    first.snapshot().digest(), OutcomeEnum.FAILED, "TENANT_INGRESS_ROUTE_DRIFT", List.of(), List.of(), List.of()),
                    passing(other, head.revision(), now)), null);
            var reusedReportId = new ReportCommand(report.reportId(), drift.changeId(), drift.revision(), drift.attempt(),
                    drift.observedAt(), drift.action(), drift.targets(), null);
            assertThatThrownBy(() -> flow.report(reusedReportId)).isInstanceOfSatisfying(DdcTenantIngressException.class,
                    failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_REPORT_STALE"));
            assertThat(flow.report(drift).state()).isEqualTo("FAILED");
            assertThat(flow.report(report).state()).isEqualTo("SUCCESS");
            assertThat(flow.taskState("801")).isEqualTo("FAILED");
            assertThat(flow.snapshotState(first.code(), 2)).isEqualTo("SERVING");
            flow.asOperator(PERMISSIONS, () -> flow.publication().retry("801", USER.actor()));
            assertThat(flow.routeHead().attempt()).isEqualTo(2);
            assertThatThrownBy(() -> flow.report(report)).isInstanceOfSatisfying(DdcTenantIngressException.class,
                    failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_REPORT_STALE"));
            flow.deliver("801", 2, "alpha");
            flow.deliver("801", 2, "bravo");
            assertThat(flow.report(fullReport(flow.routeHead(), ActionEnum.FINALIZE)).state()).isEqualTo("SUCCESS");
            assertThat(flow.identity("alpha")).isEqualTo(identity);
            assertThat(flow.owner.executed()).isEqualTo(ownerCalls);
        });
    }

    @Test
    void disabledSnapshotCannotRetireBeforeANewCommittedDrainObservationAndDoesNotConsumeLiveCapacity() throws Exception {
        withWorkflow(flow -> {
            flow.publish("811", 1, tenant("alpha", true));
            flow.deliver("811", 1, "alpha");
            var initial = fullReport(flow.routeHead(), ActionEnum.FINALIZE);
            var unobservedCurrent = withRoutes(initial, route -> route.name().equals("alpha-entry")
                    ? new RouteEvidenceDTO(route.name(), route.present(), route.uid(), route.revision(), route.fence(),
                            route.digest(), route.resourceVersion(), route.generation(), null) : route);
            assertThatThrownBy(() -> flow.report(unobservedCurrent)).isInstanceOfSatisfying(DdcTenantIngressException.class,
                    failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_EVIDENCE_INVALID"));
            assertThat(flow.snapshotState("alpha", 2)).isEqualTo("PREPARED");
            assertThat(flow.taskState("811")).isEqualTo("PUBLISHING");
            assertThat(flow.report(initial).state()).isEqualTo("SUCCESS");
            var old = flow.lease(List.of()).entries().getFirst();
            var known = new TenantIngressSnapshotKnownDTO(old.host(), old.revision(), old.digest(), old.fence());
            flow.publish("812", 2, tenant("alpha", false));
            flow.deliver("812", 1, "alpha");
            assertThat(flow.routeHead().targets().getFirst().prior()).singleElement().satisfies(
                    row -> assertThat(row.state()).isEqualTo("REVOKED"));
            assertThat(flow.report(stopRenewalWithOldRoutes(flow.routeHead(), null)).state()).isEqualTo("REVOKED");
            assertThat(flow.routeHead().targets().getFirst().prior().getFirst().drainObservedAt()).isNull();
            var observed = flow.report(stopRenewalWithOldRoutes(flow.routeHead(), 2L));
            assertThat(observed.state()).isEqualTo("DRAINING");
            var duringDrain = flow.routeHead();
            assertThat(observed.drainNotBefore()).isEqualTo(
                    duringDrain.targets().getFirst().prior().getFirst().drainObservedAt().plusSeconds(18));
            assertThatThrownBy(() -> flow.report(historyReport(duringDrain, ActionEnum.RETIRE)))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class,
                            failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_DRAIN_INCOMPLETE"));
            assertThatThrownBy(() -> flow.report(fullReport(duringDrain, ActionEnum.FINALIZE)))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class,
                            failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_DRAIN_INCOMPLETE"));
            long waitMillis = Duration.between(Instant.now(), observed.drainNotBefore()).toMillis();
            if (waitMillis > 0) {
                flow.db.queryForList("SELECT pg_sleep(?)", (waitMillis + 75) / 1000.0);
            }
            var retire = historyReport(flow.routeHead(), ActionEnum.RETIRE);
            var stillReferenced = withRoutes(retire, route -> route.name().equals("alpha-entry")
                    ? new RouteEvidenceDTO(route.name(), true, "old-route-uid", retire.history().revision(),
                            retire.history().fence(), retire.history().digest(), "9", 1L, null) : route);
            assertThatThrownBy(() -> flow.report(stillReferenced)).isInstanceOfSatisfying(DdcTenantIngressException.class,
                    failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_EVIDENCE_INVALID"));
            assertThat(flow.report(retire).state()).isEqualTo("RETIRED");
            assertThat(flow.report(retire).state()).isEqualTo("RETIRED");
            assertThat(flow.routeHead().targets().getFirst().prior()).isEmpty();
            var store = flow.context.getBean(DdcTenantIngressManagementRepository.class);
            assertThat(flow.asOperator(PERMISSIONS, () -> store.retainedSnapshotCount(ENV))).isZero();
            assertThat(flow.snapshotState("alpha", 2)).isEqualTo("REVOKED");
            assertThat(flow.lease(List.of()).entries()).isEmpty();
            assertThat(flow.lease(List.of(known)).entries()).singleElement().satisfies(entry -> {
                assertThat(entry.state()).isEqualTo(TenantIngressSnapshotStateEnum.REVOKED);
                assertThat(entry.material()).isNull();
            });
            assertThat(flow.report(fullReport(flow.routeHead(), ActionEnum.FINALIZE)).state()).isEqualTo("SUCCESS");
        });
    }

    @Test
    void compatibleHistoryDrainDoesNotHideNewDriftOfTheServingRelease() throws Exception {
        withWorkflow(flow -> {
            var alpha = tenant("alpha", true);
            var bravo = tenant("bravo", true);
            flow.publish("821", 1, alpha, bravo);
            flow.deliver("821", 1, "alpha");
            flow.deliver("821", 1, "bravo");
            assertThat(flow.report(fullReport(flow.routeHead(), ActionEnum.FINALIZE)).state()).isEqualTo("SUCCESS");
            flow.publish("822", 2, alpha, bravo);
            flow.deliver("822", 1, "alpha");
            flow.deliver("822", 1, "bravo");
            assertThat(flow.routeHead().targets().getFirst().prior().getFirst().state()).isEqualTo("SERVING");
            assertThatThrownBy(() -> flow.report(historyReport(flow.routeHead(), ActionEnum.STOP_RENEWAL)))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class,
                            failure -> assertThat(failure.code()).isEqualTo("TENANT_INGRESS_ROUTE_REPORT_STALE"));
            assertThat(flow.report(fullReport(flow.routeHead(), ActionEnum.FINALIZE)).state()).isEqualTo("SUCCESS");
            assertThat(flow.report(historyReport(flow.routeHead(), ActionEnum.STOP_RENEWAL)).state()).isEqualTo("REVOKED");
            var current = flow.routeHead();
            assertThat(current.targets().getFirst().prior().getFirst().drainObservedAt()).isNull();
            Instant now = Instant.now();
            var failing = current.targets().getLast();
            var failure = new TargetReportDTO(failing.code(), failing.host(), failing.fence(), failing.snapshot().digest(),
                    OutcomeEnum.FAILED, "TENANT_INGRESS_ROUTE_DRIFT", List.of(), List.of(), List.of());
            var report = new ReportCommand(UUID.randomUUID().toString(), current.changeId(), current.revision(),
                    current.attempt(), now, ActionEnum.OBSERVE,
                    List.of(passing(current.targets().getFirst(), current.revision(), now), failure), null);
            assertThat(flow.report(report).state()).isEqualTo("FAILED");
            assertThat(flow.snapshotState("alpha", 3)).isEqualTo("SERVING");
        });
    }

    private static TargetReportDTO passing(CurrentTargetResult target, String revision, Instant now) {
        var snapshot = target.snapshot();
        return DdcTenantIngressRoutePublicationTest.passing(target.code(), target.host(), target.authHost(), revision,
                target.fence(), snapshot == null ? null : snapshot.digest(), Set.copyOf(target.applications()),
                snapshot == null ? null : CODEC.decode(snapshot.material()), now);
    }

    private static ReportCommand fullReport(ResolveResult current, ActionEnum action) {
        Instant now = Instant.now();
        return new ReportCommand(UUID.randomUUID().toString(), current.changeId(), current.revision(), current.attempt(),
                now, action, current.targets().stream().map(target -> passing(target, current.revision(), now)).toList(), null);
    }

    private static ReportCommand historyReport(ResolveResult current, ActionEnum action) {
        Instant now = Instant.now();
        var target = current.targets().getFirst();
        var prior = target.prior().getFirst();
        return new ReportCommand(UUID.randomUUID().toString(), current.changeId(), current.revision(), current.attempt(),
                now, action, List.of(passing(target, current.revision(), now)),
                new HistoryDTO(target.code(), target.host(), prior.revision(), prior.fence(), prior.digest()));
    }

    private static ReportCommand stopRenewalWithOldRoutes(ResolveResult current, Long authObservedGeneration) {
        var report = historyReport(current, ActionEnum.STOP_RENEWAL);
        var prior = report.history();
        return withRoutes(report, route -> {
            boolean auth = route.name().equals(prior.code() + "-auth");
            if (!auth && !route.name().equals(prior.code() + "-entry")) return route;
            return new RouteEvidenceDTO(route.name(), true, "old-" + route.name(), prior.revision(), prior.fence(),
                    prior.digest(), "9", 2L, auth ? authObservedGeneration : null);
        });
    }

    private static ReportCommand withRoutes(ReportCommand report, UnaryOperator<RouteEvidenceDTO> routeChange) {
        var current = report.targets().getFirst();
        var proof = new TargetReportDTO(current.code(), current.host(), current.fence(), current.digest(), current.outcome(),
                current.reasonCode(), current.routes().stream().map(routeChange).toList(), current.services(), current.probes());
        return new ReportCommand(report.reportId(), report.changeId(), report.revision(), report.attempt(), report.observedAt(),
                report.action(), List.of(proof), report.history());
    }

    private void withWorkflow(Consumer<WorkflowFixture> assertion) throws Exception {
        withWorkflow(false, assertion);
    }

    private void withWorkflow(boolean catalog, Consumer<WorkflowFixture> assertion) throws Exception {
        try (var database = isolatedDatabase()) {
            String yaml = persistenceYaml();
            initializeSchema(database, yaml);
            var jdbc = new JdbcTemplate(database.physical());
            seedConfig(jdbc, DATA_TENANT, CONFIG_ID, CONFIG_PUBLIC_ID, ENV, "application.yml");
            SnowflakeIdGenerator.initialize(0L, Duration.ofMillis(5));
            var owner = new OwnerFixture();
            runner(database, yaml, owner, catalog).run(context -> {
                assertThat(context).hasNotFailed();
                assertion.accept(new WorkflowFixture(context, jdbc, owner));
            });
        }
    }

    private ApplicationContextRunner runner(DatabaseFixture database, String yaml, OwnerFixture owner, boolean catalog) {
        return new ApplicationContextRunner().withInitializer(context -> {
                    try {
                        new YamlPropertySourceLoader().load("tianshu-workflow-persistence",
                                        new ByteArrayResource(yaml.getBytes(StandardCharsets.UTF_8)))
                                .forEach(context.getEnvironment().getPropertySources()::addLast);
                    } catch (IOException invalid) {
                        throw new IllegalStateException("Tianshu fixture persistence settings are unavailable", invalid);
                    }
                })
                .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class,
                        EgonColaMybatisPlusAutoConfiguration.class, EgonColaShardingAutoConfiguration.class,
                        MybatisPlusInnerInterceptorAutoConfiguration.class, MybatisPlusAutoConfiguration.class,
                        DataSourceTransactionManagerAutoConfiguration.class, TransactionAutoConfiguration.class,
                        TransactionalOutboxAutoConfiguration.class, OutboxStateMachineAutoConfiguration.class,
                        OutboxMybatisPlusAutoConfiguration.class, EgonOperationLogAutoConfiguration.class))
                .withUserConfiguration(WorkflowConfiguration.class, DdcConfigDeliveryPersistenceConfiguration.class,
                        DdcAdminOutboxDispatchConfiguration.class, DdcTenantIngressSchemaConfiguration.class, DdcTenantContextExecutor.class,
                        DdcTenantIngressAccessPolicy.class, DdcConfigItemRepositoryImpl.class, DdcConfigItemConverterImpl.class,
                        DdcConfigVersionRepositoryImpl.class, DdcConfigVersionConverterImpl.class,
                        DdcPublishTaskRepositoryImpl.class, DdcPublishTaskConverterImpl.class,
                        DdcNamespaceEnvAppBindingRepositoryImpl.class, DdcNamespaceEnvAppBindingConverterImpl.class,
                        DdcTenantIngressManagementRepositoryImpl.class, DdcTenantIngressIntentConverterImpl.class,
                        DdcTenantIngressDesiredConverterImpl.class, DdcTenantIngressStepConverterImpl.class,
                        DdcTenantIngressSnapshotRepositoryImpl.class, DdcTenantIngressLeaseService.class,
                        DdcTenantIngressDocumentValidator.class, DdcTenantIngressAcceptedMaterialReader.class,
                        DdcTenantIngressPublicationService.class, DdcTenantIngressProvisioningService.class, DdcTenantIngressTaskProjection.class,
                        DdcTenantIngressRoutePublicationConfiguration.class, DdcTenantIngressRoutePublicationService.class,
                        DdcTenantIngressGateEvidenceValidator.class,
                        DdcTenantIngressDeliveryHandler.class, DdcConfigService.class, DdcConfigManifestFactory.class,
                        DdcOperationLogOutboxAdapter.ProducerConfiguration.class, PublishFailureRecorder.class)
                .withBean("ddcTenantIngressProvisioningClient", DdcTenantIngressProvisioningClient.class, () -> owner)
                .withBean("jacksonObjectMapper", ObjectMapper.class, () -> JSON)
                .withBean("ddcTenantRegistry", DdcTenantRegistry.class, DdcTenantIngressWorkflowPersistenceIT::registry)
                .withBean("egon.cola.component.tianshu.admin-top.egon.cola.component.tianshu.admin.config.DdcAdminProperties",
                        DdcAdminProperties.class, DdcAdminProperties::new)
                .withBean("operationLogContextProvider", Supplier.class, () -> (Supplier<OperationLogContextDTO>) () ->
                        new OperationLogContextDTO(DATA_TENANT, "USER", USER.actor(), null, "JOB",
                                null, null, null, null, null, null))
                .withPropertyValues("TIANSHU_JDBC_URL=" + database.url(), "TIANSHU_DB_USERNAME=" + database.physical().getUser(),
                        "TIANSHU_DB_PASSWORD=" + database.physical().getPassword(),
                        "mybatis-plus.mapper-locations=classpath*:mybatis/mapper/tianshu/**/*.xml,classpath*:mapper/outbox/**/*.xml",
                        "egon.cola.component.transactional-outbox.enabled=true",
                        "egon.cola.component.transactional-outbox.polling.enabled=false",
                        "egon.cola.component.transactional-outbox.cleanup.enabled=false",
                        "egon.cola.component.transactional-outbox.state-machine.execution-timeout=1s",
                        "egon.cola.component.transactional-outbox.node-id=ingress-workflow-test",
                        "egon.cola.component.mybatis-plus.operation-log.enabled=true",
                        "egon.cola.component.mybatis-plus.operation-log.write-mode=OUTBOX",
                        "egon.cola.component.mybatis-plus.operation-log.source-service=tianshu-admin",
                        DdcTenantIngressProperties.ON + "=true")
                .withPropertyValues(provisioningSettings(catalog));
    }

    private static String[] provisioningSettings(boolean catalog) {
        String prefix = DdcTenantIngressProvisioningProperties.PREFIX;
        var properties = new ArrayList<>(List.of(prefix + ".enabled=true", prefix + ".portal-environment=fixture-ui",
                prefix + ".permission-namespace=fixture-permissions", prefix + ".permission-environment=" + ENV));
        for (var endpoint : Map.of("identity-endpoint", DdcTenantIngressProvisioningProperties.IDENTITY_EXECUTE,
                "authorization-endpoint", DdcTenantIngressProvisioningProperties.AUTHORIZATION_EXECUTE).entrySet()) {
            String path = prefix + "." + endpoint.getKey();
            properties.addAll(List.of(path + ".url=https://owner.example.test" + endpoint.getValue(),
                    path + ".registration-id=owner-fixture", path + ".app-id=tianshu",
                    path + ".issuer=https://identity.example.test/platform", path + ".audience=https://owner.example.test/api",
                    path + ".context=PLATFORM"));
        }
        for (String app : catalog ? CATALOG_APPS.subList(1, CATALOG_APPS.size()) : List.of("tianshu")) {
            String workbench = prefix + ".workbenches." + app;
            properties.addAll(List.of(workbench + ".display-name=" + app, workbench + ".version=1.0",
                    workbench + ".contract-version=workbench-1", workbench + ".compatible-host-range=>=1.0 <2.0"));
        }
        if (catalog) {
            properties.addAll(List.of(prefix + ".catalog-gated-bindings=test1,test2",
                    prefix + ".catalog-gate-expires-at=" + OCCURRED.plusSeconds(600),
                    prefix + ".authorization-policy-profile-digest=" + POLICY_PROFILE));
        }
        return properties.toArray(String[]::new);
    }

    private void initializeSchema(DatabaseFixture database, String yaml) throws Exception {
        var path = Files.createFile(scratch.resolve("target.yml"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        Files.writeString(path, yaml
                .replace("\"${TIANSHU_JDBC_URL:${spring.datasource.url}}\"", JSON.writeValueAsString(database.url()))
                .replace("\"${TIANSHU_DB_USERNAME:${spring.datasource.username}}\"",
                        JSON.writeValueAsString(database.physical().getUser()))
                .replace("\"${TIANSHU_DB_PASSWORD:${spring.datasource.password}}\"",
                        JSON.writeValueAsString(database.physical().getPassword())));
        try {
            DdcPersistenceMigrationCli.main(new String[]{"initialize", "--target-config", path.toString()});
        } finally {
            Files.deleteIfExists(path);
        }
    }

    private static String persistenceYaml() throws IOException {
        try (var topology = new ClassPathResource("egon-tianshu-persistence.yml").getInputStream();
             var manifest = new ClassPathResource("db/egon-outbox-mp/manifest.json").getInputStream()) {
            String yaml = new String(topology.readAllBytes(), StandardCharsets.UTF_8);
            boolean coordinated = false;
            for (var script : JSON.readTree(manifest).path("scripts")) {
                if ("20261122_001".equals(script.path("version").asText())) coordinated = true;
            }
            if (!coordinated || yaml.contains("egon_cola_outbox_queue_member")) return yaml;
            return yaml.replace("ignored-tables: [egon_cola_outbox_message, ddl_history]",
                            "ignored-tables: [egon_cola_outbox_message, egon_cola_outbox_queue_member, egon_cola_outbox_queue_lease, ddl_history]")
                    .replace("            egon_cola_outbox_message: { type: SINGLE, data-source: tianshu_0, schema: egon_outbox }",
                            "            egon_cola_outbox_queue_member: { type: SINGLE, data-source: tianshu_0, schema: egon_outbox }\n"
                                    + "            egon_cola_outbox_queue_lease: { type: SINGLE, data-source: tianshu_0, schema: egon_outbox }\n"
                                    + "            egon_cola_outbox_message: { type: SINGLE, data-source: tianshu_0, schema: egon_outbox }");
        }
    }

    private static DatabaseFixture isolatedDatabase() throws SQLException {
        String adminUrl = required("TIANSHU_TENANT_INGRESS_WORKFLOW_PG_ADMIN_URL");
        if (!adminUrl.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]{1,5}/postgres")) {
            throw new IllegalArgumentException("A fresh PostgreSQL fixture requires an isolated loopback admin URL");
        }
        String user = required("TIANSHU_TENANT_INGRESS_WORKFLOW_PG_USER");
        String password = System.getenv().getOrDefault("TIANSHU_TENANT_INGRESS_WORKFLOW_PG_PASSWORD", "");
        var admin = dataSource(adminUrl, user, password);
        requirePrimary(admin, "postgres");
        String name = "tianshu_t08_" + UUID.randomUUID().toString().replace("-", "");
        new JdbcTemplate(admin).execute("CREATE DATABASE " + name);
        String url = adminUrl.substring(0, adminUrl.lastIndexOf('/') + 1) + name;
        var physical = dataSource(url, user, password);
        var database = new DatabaseFixture(admin, physical, name, url);
        try {
            requirePrimary(physical, name);
            return database;
        } catch (SQLException | RuntimeException | AssertionError rejected) {
            database.close();
            throw rejected;
        }
    }

    private static PGSimpleDataSource dataSource(String url, String user, String password) {
        var source = new PGSimpleDataSource();
        source.setURL(url);
        source.setUser(user);
        source.setPassword(password);
        source.setConnectTimeout(4);
        source.setSocketTimeout(25);
        return source;
    }

    private static void requirePrimary(PGSimpleDataSource source, String name) throws SQLException {
        try (var connection = source.getConnection(); var statement = connection.createStatement();
             var selected = statement.executeQuery("SELECT current_database(), host(inet_server_addr()), NOT pg_is_in_recovery()")) {
            assertThat(selected.next()).isTrue();
            assertThat(selected.getString(1)).isEqualTo(name);
            assertThat(selected.getString(2)).isEqualTo("127.0.0.1");
            assertThat(selected.getBoolean(3)).isTrue();
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing test configuration " + name);
        return value;
    }

    private static DdcTenantRegistry registry() {
        var settings = new DdcTenantAdminProperties();
        settings.setBindings(List.of(new DdcTenantBindingDTO(DATA_TENANT, OWNER, true),
                new DdcTenantBindingDTO(FOREIGN_TENANT, FOREIGN.identityTenantId(), true)));
        return new DdcTenantRegistry(settings);
    }

    private static void seedConfig(JdbcTemplate jdbc, long tenant, long config, String publicId, String env, String resource) {
        jdbc.update("""
                INSERT INTO public.ddc_config_item_t0 (id,tenant_id,create_user_id,create_time,update_user_id,update_time,
                    public_id,biz_code,app_code,env,namespace,config_key,config_value,value_type,current_version,created_at,updated_at)
                VALUES (?,?,'fixture',now(),'fixture',now(),?,'xingyuan','tenant-ingress',?,'platform-tenant-ingress',?,?,
                    'YAML',1,current_timestamp AT TIME ZONE 'UTC',current_timestamp AT TIME ZONE 'UTC')
                """, config, tenant, publicId, env, resource, document(tenant("seed-input", true)));
    }

    private static String document(TenantInputBO... tenants) {
        var root = JSON.createObjectNode();
        var document = root.putObject("tenantIngress").put("schemaVersion", 1).put("environment", ENV).put("domainSuffix", SUFFIX);
        var entries = document.putArray("tenants");
        for (var tenant : tenants) {
            var json = entries.addObject().put("code", tenant.code()).put("name", tenant.name())
                    .put("hostname", tenant.code() + "." + SUFFIX).put("enabled", tenant.enabled());
            json.putObject("provisioning").put("mode", "create").put("initialAdminSubject", ADMIN);
            tenant.apps().forEach(json.putArray("applications")::add);
        }
        // JSON syntax is a supported YAML representation and avoids a fixture-only serializer.
        return root.toString();
    }

    private static TenantInputBO tenant(String code, boolean enabled) {
        return new TenantInputBO(code, code, enabled, List.of("portal"));
    }

    private static DdcPublishRequest request(String change, long expected, TenantInputBO... tenants) {
        var request = new DdcPublishRequest();
        request.setBizCode("xingyuan");
        request.setAppCode("tenant-ingress");
        request.setEnv(ENV);
        request.setResourceName("application.yml");
        request.setFormat("YAML");
        request.setContent(document(tenants));
        request.setChangeId(change);
        request.setExpectedVersion(expected);
        return request;
    }

    private static JsonNode read(String json) {
        try {
            return JSON.readTree(json);
        } catch (IOException invalid) {
            throw new AssertionError("Expected JSON fixture material", invalid);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(15, TimeUnit.SECONDS)) throw new AssertionError("Fixture synchronization expired");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Fixture synchronization interrupted", stopped);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @MapperScan(basePackageClasses = DdcConfigItemMapper.class, lazyInitialization = "true")
    @EnableConfigurationProperties(DdcTenantIngressProvisioningProperties.class)
    static class WorkflowConfiguration extends DdcOutboxConfiguration {
        @Override
        @Bean({"ddcPublishClock", "egonColaMybatisPlusClock"})
        public Clock ddcPublishClock() {
            return CLOCK;
        }

        @Bean("ddcTenantIngressProvisionCommandFactory")
        DdcTenantIngressProvisionCommandFactory commands() {
            return new DdcTenantIngressProvisionCommandFactory(JSON);
        }

        @Bean("ddcTenantIngressOwnerReceiptCodec")
        DdcTenantIngressOwnerReceiptCodec receipts() {
            return new DdcTenantIngressOwnerReceiptCodec(JSON);
        }

        @Bean("ddcTenantIngressMaterialFactory")
        DdcTenantIngressMaterialFactory materials(@Qualifier("ddcTenantIngressOwnerReceiptCodec") DdcTenantIngressOwnerReceiptCodec receipts,
                DdcTenantIngressProvisioningProperties properties) {
            return new DdcTenantIngressMaterialFactory(properties, JSON, receipts);
        }

        @Bean("ddcTenantIngressTransactionTemplate")
        TransactionTemplate leases(@Qualifier("transactionManager") PlatformTransactionManager manager) {
            return new DdcTenantIngressConfiguration().authorityTransaction(manager);
        }

        @Bean("ddcTenantIngressClock")
        Clock leaseClock() {
            return CLOCK;
        }

        @Bean("tenantIngressMaterialCodec")
        TenantIngressMaterialCodec materialCodec() {
            return CODEC;
        }

        @Bean("ddcTenantIngressProperties")
        DdcTenantIngressProperties ingressProperties() {
            return new DdcTenantIngressProperties(ENV, Map.of());
        }

        @Bean("ddcConfigPublicationPolicyResolver")
        DdcConfigManifestFactory.PublicationPolicyResolver unrelatedNativePublication() {
            return (tenant, scope) -> { throw new AssertionError("Ingress must bypass native rollout policy"); };
        }
    }

    private record DatabaseFixture(PGSimpleDataSource admin, PGSimpleDataSource physical, String name, String url)
            implements AutoCloseable {
        @Override
        public void close() {
            new JdbcTemplate(admin).execute("DROP DATABASE " + name + " WITH (FORCE)");
        }
    }

    private record TenantInputBO(String code, String name, boolean enabled, List<String> apps) {
        private TenantInputBO {
            apps = List.copyOf(apps);
        }
    }

    private record OwnerCallBO(String action, DdcTenantIngressProvisionCommandBO command) { }
    private record PendingOwnerBO(String change, String action, CountDownLatch entered, CountDownLatch release) { }

    private static class OwnerFixture implements DdcTenantIngressProvisioningClient {
        private final List<OwnerCallBO> called = new CopyOnWriteArrayList<>();
        private final Map<String, String> ids = new ConcurrentHashMap<>();
        private final AtomicLong sequence = new AtomicLong(9410000L);
        private volatile String failAuthorizationFor;
        private volatile PendingOwnerBO pending;

        List<OwnerCallBO> calls() {
            return List.copyOf(called);
        }

        List<OwnerCallBO> executed() {
            return called.stream().filter(call -> !"VALIDATE".equals(call.action())).toList();
        }

        @Override
        public String validateIdentity(DdcTenantIngressProvisionCommandBO command) {
            record("VALIDATE", command);
            return identity(command, null, ids.get(command.bindingCode()));
        }

        @Override
        public String executeIdentity(DdcTenantIngressProvisionCommandBO command, String step) {
            record(step, command);
            String id = ids.get(command.bindingCode());
            if (id == null && command.changeId().equals(command.originChangeId()) && "IDENTITY".equals(step)) {
                id = ids.computeIfAbsent(command.bindingCode(), key -> Long.toString(sequence.incrementAndGet()));
            }
            return identity(command, step, Objects.requireNonNull(id, "Missing fixture origin proof"));
        }

        @Override
        public String executeAuthorization(DdcTenantIngressProvisionCommandBO command, String tenantId, String subject) {
            return executeAuthorization(command, tenantId, subject, null);
        }

        @Override
        public String executeAuthorization(DdcTenantIngressProvisionCommandBO command, String tenantId, String subject, String profileDigest) {
            record("AUTHORIZATION", command);
            assertThat(tenantId).isEqualTo(ids.get(command.bindingCode()));
            assertThat(subject).isEqualTo(command.initialAdminSubject());
            if (command.bindingCode().equals(failAuthorizationFor)) {
                throw new DdcTenantIngressException(503, "TENANT_INGRESS_FIXTURE_AUTHORIZATION_UNAVAILABLE");
            }
            var result = JSON.createObjectNode().put("outcome", "PROVISIONED").put("step", "AUTHORIZATION")
                    .put("changeId", command.changeId()).put("bindingCode", command.bindingCode())
                    .put("desiredRevision", command.desiredRevision()).put("requestDigest", command.requestDigest())
                    .put("environment", command.environment()).put("identityTenantId", tenantId);
            command.applications().forEach(result.putArray("applications")::add);
            if (profileDigest != null) {
                assertThat(profileDigest).isEqualTo(POLICY_PROFILE);
                result.put("policyProfileVersion", 2).put("policyProfileDigest", profileDigest);
                var decisions = result.putArray("applicationResults");
                command.applications().forEach(app -> decisions.addObject().put("application", app).put("decision",
                        Set.of("portal", "tianquan-jianshen").contains(app) ? "SKIP_DEFAULT_ROLE" : "INITIALIZED"));
            }
            return canonical(result);
        }

        private void record(String step, DdcTenantIngressProvisionCommandBO command) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            called.add(new OwnerCallBO(step, command));
            var active = pending;
            if (active != null && step.equals(active.action()) && command.changeId().equals(active.change())) {
                active.entered().countDown();
                await(active.release());
            }
        }

        private static String identity(DdcTenantIngressProvisionCommandBO command, String step, String id) {
            var result = JSON.createObjectNode().put("outcome", step == null ? "VALIDATED" : "COMPLETED").put("step", step)
                    .put("changeId", command.changeId()).put("originChangeId", command.originChangeId())
                    .put("bindingCode", command.bindingCode()).put("desiredRevision", command.desiredRevision())
                    .put("requestDigest", command.requestDigest()).put("environment", command.environment()).put("mode", command.mode())
                    .put("identityTenantId", id).put("identityTenantCode", id == null ? null : command.bindingCode())
                    .put("adminSubject", command.initialAdminSubject()).put("tenantState", id == null ? null : "ACTIVE")
                    .put("identityState", "ACTIVE").put("membershipState", id == null ? null : "ACTIVE")
                    .put("issuer", "CLIENTS".equals(step) ? "https://" + command.authHost() : null);
            var apps = result.putArray("applications");
            if ("CLIENTS".equals(step)) {
                for (String app : command.applications()) {
                    String route = "tianquan-jianshen".equals(app) ? "jianshen" : app;
                    String base = "https://" + command.host() + "/" + route;
                    String registration = route + "-path-v1";
                    var client = apps.addObject().put("app", app).put("registrationId", registration)
                            .put("clientId", "fixture-" + command.bindingCode() + "-" + app)
                            .put("resource", base + "/api").put("redirectUri", base + "/auth/oidc/callback/" + registration)
                            .put("popupRedirectUri", "portal".equals(app) ? null : base + "/auth/oidc/popup/" + registration)
                            .put("embeddedPopupRedirectUri", "portal".equals(app) ? null
                                    : "https://" + command.host() + "/auth/oidc/child-popup/" + app + "/" + registration);
                    List.of("openid", "profile", app + ":entry").stream().sorted().forEach(client.putArray("scopes")::add);
                }
            }
            return canonical(result);
        }

        private static String canonical(JsonNode json) {
            return new String(CODEC.canonicalBytes(json), StandardCharsets.UTF_8);
        }
    }

    private record WorkflowFixture(ApplicationContext context, JdbcTemplate db, OwnerFixture owner) {
        DdcTenantIngressPublicationService publication() {
            return context.getBean(DdcTenantIngressPublicationService.class);
        }

        ResolveResult routeHead() {
            return context.getBean(DdcTenantIngressRoutePublicationService.class).resolve("fixture-yuheng");
        }

        ReportResult report(ReportCommand command) {
            return context.getBean(DdcTenantIngressRoutePublicationService.class).report("fixture-yuheng", command);
        }

        <T> T asOperator(Set<String> permissions, Supplier<T> action) {
            var old = SecurityContextHolder.getContext();
            var current = SecurityContextHolder.createEmptyContext();
            var identity = new IdentityPrincipal(OPERATOR, OWNER, "fixture-token", Set.of("tianshu-admin-web"), OCCURRED,
                    OCCURRED.plusSeconds(900), AuthenticationContext.password());
            var access = new SystemAuthorizationSnapshot(OWNER, OPERATOR, Long.toString(DATA_TENANT), "tianshu-admin", 1L, 1L,
                    List.of("fixture-role"), permissions, Map.of(), Map.of(), "fixture-snapshot", OCCURRED, OCCURRED.plusSeconds(900));
            current.setAuthentication(new Rbac3AuthenticationToken(new Rbac3UserDetails(identity, access)));
            SecurityContextHolder.setContext(current);
            try {
                return context.getBean(DdcTenantContextExecutor.class).call(USER, action);
            } finally {
                SecurityContextHolder.setContext(old);
            }
        }

        void publish(String change, long expected, TenantInputBO... tenants) {
            var result = asOperator(PERMISSIONS, () -> publication().publish(request(change, expected, tenants), USER.actor()));
            assertThat(result.getStatus()).isEqualTo("PUBLISHING");
        }

        void reserveForForeignOwner(String code) {
            seedConfig(db, FOREIGN_TENANT, FOREIGN_CONFIG_ID, "910002", "foreign", "foreign.yml");
            db.update("""
                    INSERT INTO public.ddc_config_version_t0 (id,tenant_id,create_user_id,create_time,update_user_id,update_time,
                        public_id,config_id,app_code,env,namespace,config_key,config_revision,created_at,manifest_json)
                    VALUES (410202,?,'fixture',now(),'fixture',now(),'910003',?,'tenant-ingress','foreign',
                        'platform-tenant-ingress','foreign.yml',1,now(),'{"schemaVersion":"1"}'::jsonb)
                    """, FOREIGN_TENANT, FOREIGN_CONFIG_ID);
            var store = context.getBean(DdcTenantIngressManagementRepository.class);
            var tx = context.getBean("ddcPublishTransactionTemplate", TransactionTemplate.class);
            context.getBean(DdcTenantContextExecutor.class).call(FOREIGN, () -> tx.execute(status -> {
                String host = code + "." + SUFFIX;
                String digest = CODEC.digest(JSON.createObjectNode());
                store.acceptDesired(new AcceptDesiredCommand(FOREIGN_CONFIG_ID, 1, "4010", "{}", digest));
                return store.reserveIntent(new ReserveIntentCommand("foreign", code, host, "auth-" + host,
                        "create", null, ADMIN, "4010", 1L, digest, "{}"));
            }));
        }

        DeliveryContext event(String change, int attempt, String code) {
            return event(DdcTenantIngressChangedEvent.eventId(DATA_TENANT, change, attempt, code));
        }

        DeliveryContext event(String id) {
            return db.queryForObject("""
                    SELECT message_id,channel,destination,payload,content_type,schema_version,headers_json
                    FROM egon_outbox.egon_cola_outbox_message WHERE message_id=?
                    """, (row, index) -> new DeliveryContext(row.getString("message_id"), row.getString("channel"),
                    row.getString("destination"), row.getString("payload"), row.getString("content_type"),
                    row.getString("schema_version"), JSON.convertValue(read(row.getString("headers_json")), new TypeReference<>() { }),
                    null, 1, 4, Instant.now().plusSeconds(20)), id);
        }

        DeliveryResult deliver(String change, int attempt, String code) {
            var result = tryDeliver(event(change, attempt, code));
            assertThat(result.kind()).as("delivery %s/%s/%s", change, attempt, code).isEqualTo(DeliveryResult.Kind.SUCCESS);
            return result;
        }

        DeliveryResult tryDeliver(DeliveryContext event) {
            return context.getBean(DdcTenantIngressDeliveryHandler.class).deliver(event);
        }

        TenantIngressSnapshotLeaseResponseDTO lease(
                List<TenantIngressSnapshotKnownDTO> known) {
            return context.getBean(DdcTenantIngressLeaseService.class).resolve(
                    new TenantIngressSnapshotLeaseRequestDTO("t08-pod:t08-boot", known), Set.of("portal"));
        }

        void withRejectedOutboxMessage(String id, Runnable scenario) {
            assertThat(UUID.fromString(id).toString()).isEqualTo(id);
            db.execute("CREATE SEQUENCE public.ingress_fixture_outbox_witness");
            db.execute("ALTER TABLE " + OUTBOX + " ADD CONSTRAINT fixture_reject_message CHECK (message_id <> '"
                    + id + "' OR nextval('public.ingress_fixture_outbox_witness') < 0) NOT VALID");
            try {
                scenario.run();
                assertThat(number("SELECT is_called::integer FROM public.ingress_fixture_outbox_witness")).isEqualTo(1);
            } finally {
                db.execute("ALTER TABLE " + OUTBOX + " DROP CONSTRAINT fixture_reject_message");
                db.execute("DROP SEQUENCE public.ingress_fixture_outbox_witness");
            }
        }

        Map<String, List<String>> rows() {
            var result = new LinkedHashMap<String, List<String>>();
            for (String table : TABLES) {
                result.put(table, db.queryForList("SELECT to_jsonb(row)::text FROM " + table + " row ORDER BY id", String.class));
            }
            return Map.copyOf(result);
        }

        long number(String sql, Object... args) {
            return Objects.requireNonNull(db.queryForObject(sql, Long.class, args));
        }

        int ingressEvents() {
            return Math.toIntExact(number("SELECT count(*) FROM " + OUTBOX + " WHERE channel=?", CHANNEL));
        }

        long publishedRevision() {
            return number("SELECT published_version FROM public.ddc_config_item_t0 WHERE id=?", CONFIG_ID);
        }

        long identity(String code) {
            return number("SELECT identity_tenant_id FROM public.ddc_tenant_ingress_intent_t0 WHERE tenant_id=? AND code=?", DATA_TENANT, code);
        }

        long fence(String code) {
            return number("SELECT fence FROM public.ddc_tenant_ingress_intent_t0 WHERE tenant_id=? AND code=?", DATA_TENANT, code);
        }

        String taskState(String change) {
            return db.queryForObject("SELECT status FROM public.ddc_publish_task_t0 WHERE change_id=?", String.class, change);
        }

        String desired(String change) {
            return db.queryForObject("SELECT state FROM public.ddc_tenant_ingress_desired_t0 WHERE change_id=?", String.class, change);
        }

        String snapshotState(String code, long revision) {
            return db.queryForList("""
                    SELECT s.state FROM public.ddc_tenant_ingress_snapshot_t0 s
                    JOIN public.ddc_tenant_ingress_binding_t0 b ON b.tenant_id=s.tenant_id AND b.id=s.binding_id
                    WHERE b.host=? AND s.revision=?
                    """, String.class, code + "." + SUFFIX, revision).stream().findFirst().orElse(null);
        }

        List<String> successfulReceipts(String change) {
            return db.queryForList("""
                    SELECT to_jsonb(s)::text FROM public.ddc_tenant_ingress_step_t0 s
                    WHERE change_id=? AND state='SUCCEEDED' ORDER BY id
                    """, String.class, change);
        }
    }
}
