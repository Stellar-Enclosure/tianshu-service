package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.mybatis.operationlog.OperationLogRecorder;
import top.egon.cola.component.outbox.api.OutboxMessage;
import top.egon.cola.component.outbox.api.TransactionalOutbox;
import top.egon.cola.component.outbox.common.exception.OutboxValidationException;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcAdminProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.EndpointBO;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressSchemaConfiguration;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigItemBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigVersionBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.ProvisioningBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigPreviewQuery;
import top.egon.cola.component.tianshu.admin.model.dto.DdcPublishRequest;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigPreviewVO;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigItemRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigVersionRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcPublishTaskRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.AcceptDesiredCommand;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.ReserveIntentCommand;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.service.publish.DdcPendingPublishDispatcher;
import top.egon.cola.component.tianshu.admin.service.publish.PublishFailureRecorder;
import top.egon.cola.component.tianshu.format.DdcChecksum;
import top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceTokenContext;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.APP_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.BIZ_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.ENV;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.FORMAT;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.NAMESPACE_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.RESOURCE_NAME;

class DdcTenantIngressPublicationServiceTest {
    private static final long OWNER = 41L;
    private static final long CONFIG = 101L;
    private static final String CONFIG_PUBLIC_ID = "1010";
    private static final String BODY = "validated test document";
    private static final String DOMAIN = "stellar.k8s.internal.egon.top";
    private static final Instant NOW = Instant.parse("2026-12-02T06:17:30Z");
    private static final LocalDateTime UTC_NOW = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());
    private static final TenantIngressMaterialCodec CODEC = new TenantIngressMaterialCodec(MAPPER);
    static final String PROFILE = "b7a9fb1978b0e44ff424a879c69cfb596dc726b41b54259532bcb0d0f800eadd";
    private static final Instant GATE_EXPIRY = NOW.plusSeconds(600);

    @Test
    void reservedIngressTaskCannotEnterNativeDispatch() {
        var evidence = JSON.objectNode().put("schemaVersion", 1).put("kind", "TENANT_INGRESS").put("phase", "PROVISIONING");
        evidence.putArray("targets");
        var task = DdcPublishTaskBO.builder().bizCode("xingyuan").appCode("tenant-ingress")
                .env("test").namespace("platform-tenant-ingress").resourceName("application.yml")
                .platformEvidence(evidence).build();

        assertThat(DdcPendingPublishDispatcher.isNative(task)).isFalse();
        assertThat(DdcTenantIngressPublicationService.isTenantIngress(task)).isTrue();
        assertThat(DdcPendingPublishDispatcher.isNative(task.setAppCode("unrelated"))).isFalse();
        assertThat(DdcTenantIngressPublicationService.isTenantIngress(task)).isFalse();
        evidence.remove("kind");
        assertThat(DdcPendingPublishDispatcher.isNative(task.setAppCode("tenant-ingress"))).isFalse();
        assertThat(DdcTenantIngressPublicationService.isTenantIngress(task)).isFalse();
    }

    @Test
    void writesImmutableMaterialAndExactUtcOutboxHintsAfterReadOnlyValidation() throws Exception {
        TenantBO enabled = adopt("alpha", "201", true);
        TenantBO disabled = adopt("beta", "202", false);
        var document = document(enabled, disabled);
        var f = new Fixture(document);

        var outcome = f.service.publish(request("301", 1L), "caller supplied");

        assertThat(outcome.getStatus()).isEqualTo("PUBLISHING");
        assertThat(outcome.getTargetVersion()).isEqualTo(2L);
        assertThat(outcome.getTargetCount()).isEqualTo(2);
        assertThat(outcome.getAckCount()).isZero();
        assertThat(f.validatedCodes).containsExactly("alpha", "beta");
        var desired = f.committedDesired;
        JsonNode envelope = DdcConfigCanonicalJson.parse(desired.material().getBytes(StandardCharsets.UTF_8));
        assertThat(envelope.size()).isEqualTo(3);
        assertThat(envelope.path("schemaVersion").isInt()).isTrue();
        assertThat(envelope.path("kind").textValue()).isEqualTo("TENANT_INGRESS_DESIRED");
        assertThat(desired.digest()).isEqualTo(CODEC.digest(envelope)).isNotEqualTo(document.digest());
        var schema = new DdcTenantIngressSchemaConfiguration().ddcTenantIngressDraft07Schema(MAPPER);
        var realReader = new DdcTenantIngressAcceptedMaterialReader(CODEC, new DdcTenantIngressDocumentValidator(schema, CODEC));
        assertThat(realReader.read(desired)).isEqualTo(document);
        assertThat(f.config.getPublishedVersion()).isEqualTo(2L);
        assertThat(f.committedTask.getOperator()).isEqualTo("verified");
        assertThat(f.committedTask.getCreatedAt()).isEqualTo(UTC_NOW);

        var origin = ArgumentCaptor.forClass(ReserveIntentCommand.class);
        verify(f.management, times(2)).reserveIntent(origin.capture());
        for (ReserveIntentCommand input : origin.getAllValues()) {
            var frozen = DdcConfigCanonicalJson.parse(input.originDefinition().getBytes(StandardCharsets.UTF_8));
            assertThat(input.originDigest()).isEqualTo(CODEC.digest(frozen)).isNotEqualTo(document.digest());
            assertThat(frozen.path("requestDigest").textValue()).isEqualTo(document.digest());
            assertThat(frozen.path("originChangeId").textValue()).isEqualTo("301");
        }
        var version = ArgumentCaptor.forClass(DdcConfigVersionBO.class);
        verify(f.versions).insert(version.capture());
        assertThat(version.getValue().getCreatedAt()).isEqualTo(UTC_NOW);
        assertThat(version.getValue().getNamespace()).isEqualTo(NAMESPACE_CODE);
        var versionManifest = version.getValue().getManifestJson();
        assertThat(versionManifest.path("schemaVersion").textValue()).isEqualTo("1");
        assertThat(versionManifest.path("kind")).isEqualTo(envelope.path("kind"));
        assertThat(versionManifest.path("document")).isEqualTo(envelope.path("document"));
        verify(f.management).advanceIntentFence(argThat(intent -> "beta".equals(intent.code())), eq(true));

        assertThat(f.messages).extracting(OutboxMessage::destination).containsExactly("test/alpha", "test/beta");
        var message = f.messages.getFirst();
        assertThat(message.channel()).isEqualTo(DdcTenantIngressChangedEvent.CHANNEL);
        assertThat(message.headers()).containsExactlyInAnyOrderEntriesOf(Map.of("tenantId", "41",
                "eventType", "tianshu.tenant-ingress.v1"));
        assertThat(message.schemaVersion()).isEqualTo("1");
        String eventId = DdcTenantIngressChangedEvent.eventId(OWNER, "301", 1, "alpha");
        assertThat(message.messageId()).isEqualTo(eventId);
        assertThat(message.idempotencyKey()).isEqualTo(eventId);
        var wire = MAPPER.readTree(MAPPER.writeValueAsBytes(message.payload()));
        assertThat(Set.copyOf(wire.properties().stream().map(Map.Entry::getKey).toList())).containsExactlyInAnyOrder(
                "eventId", "schemaVersion", "environment", "bindingCode", "desiredRevision", "occurredAt");
        assertThat(wire.path("occurredAt").textValue()).isEqualTo(NOW.toString());
        assertThat(wire.path("desiredRevision").textValue()).isEqualTo("2");
        assertThat(wire.path("schemaVersion").isIntegralNumber()).isTrue();
    }

    @Test
    void omissionOfPreviouslyAcceptedDisabledTenantFailsBeforeOwnerCallsOrWrites() {
        var f = new Fixture(document(adopt("alpha", "201", true)));
        var disabled = adopt("beta", "202", false);
        f.currentDesired(document(disabled), "300", "PUBLISHING", 1);
        f.currentIntents(intent(disabled, "300", null, true));

        assertThatThrownBy(() -> f.service.publish(request("301", 3L), "caller"))
                .isInstanceOfSatisfying(DdcTenantIngressException.class,
                        rejected -> assertThat(rejected.status()).isEqualTo(409))
                .hasMessage("TENANT_INGRESS_EXPLICIT_DISABLE_REQUIRED");

        verifyNoInteractions(f.ownerClient, f.outbox, f.versions);
        verify(f.items, never()).update(any());
        verify(f.management, never()).lockIntents(ENV);
    }

    @Test
    void pendingCreateValidatesTheOriginalFrozenCommandBeforeAnyAcceptanceWrites() {
        var original = create("alpha", true, List.of("portal"));
        var priorDocument = document(original);
        var candidate = document(create("alpha", true, List.of("portal", "tianshu")));
        var factory = new DdcTenantIngressProvisionCommandFactory(MAPPER);
        var originalCommand = factory.current(priorDocument, original, "300", 2L, null);
        var f = new Fixture(candidate);
        f.currentDesired(priorDocument, "300", "PUBLISHING", 1);
        f.currentIntents(new DdcTenantIngressIntentBO(1L, ENV, "alpha", originalCommand.host(), originalCommand.authHost(),
                "create", null, original.provisioning().initialAdminSubject(), null, "300", 2L,
                factory.digest(originalCommand), factory.canonical(originalCommand), 1L, false, 0L));
        when(f.ownerClient.validateIdentity(originalCommand))
                .thenThrow(new DdcTenantIngressException(503, "TENANT_INGRESS_OWNER_UNAVAILABLE"));

        assertThatThrownBy(() -> f.service.publish(request("301", 3L), "caller"))
                .hasMessage("TENANT_INGRESS_OWNER_UNAVAILABLE");

        verify(f.ownerClient).validateIdentity(originalCommand);
        verify(f.management, never()).lockIntents(ENV);
        verifyNoInteractions(f.outbox, f.versions);
    }

    @Test
    void previewAndDraftExposeOnlyCodeDifferencesWithoutAnyProvisioning() {
        var f = new Fixture(document(adopt("alpha", "201", true)));
        when(f.items.findByBizCodeAndEnvAndAppCodeAndResourceName(BIZ_CODE, ENV, APP_CODE, RESOURCE_NAME))
                .thenReturn(Optional.empty());

        var preview = f.service.preview(DdcConfigPreviewQuery.builder().bizCode(BIZ_CODE).env(ENV)
                .appCode(APP_CODE).content(BODY).build());
        assertThat(preview.changes()).extracting(DdcConfigPreviewVO.ConfigChangeVO::key).containsExactly("alpha");
        assertThat(preview.targets()).isEmpty();
        assertThat(preview.secretReferences()).isEmpty();
        var draft = f.service.freezeDraft(null, BODY);
        assertThat(draft.path("schemaVersion").textValue()).isEqualTo("1");
        assertThat(draft.path("kind").textValue()).isEqualTo("TENANT_INGRESS_DRAFT");
        verifyNoInteractions(f.ownerClient, f.outbox, f.versions);
    }

    @Test
    void changedHeadAfterOwnerValidationCannotCommit() {
        var f = new Fixture(document(adopt("alpha", "201", true)));
        when(f.items.findForPublishByBizCodeAndEnvAndAppCodeAndResourceName(BIZ_CODE, ENV, APP_CODE, RESOURCE_NAME))
                .thenReturn(Optional.of(f.config), Optional.of(item().setCurrentVersion(2L)));

        assertThatThrownBy(() -> f.service.publish(request("301", 1L), "caller"))
                .hasMessage("TENANT_INGRESS_STALE_WRITE");
        assertThat(f.validatedCodes).containsExactly("alpha");
        verify(f.management, never()).acceptDesired(any());
        verifyNoInteractions(f.outbox, f.versions);
    }

    @Test
    void supersedesPriorAcceptedAttemptAndFencesBothApplicationRemovalAndDisable() {
        var previousAlpha = adopt("alpha", "201", true, "portal", "tianshu");
        var previousBeta = adopt("beta", "202", true);
        var nextAlpha = adopt("alpha", "201", true, "portal");
        var nextBeta = adopt("beta", "202", false);
        var f = new Fixture(document(nextAlpha, nextBeta));
        var priorDesired = f.currentDesired(document(previousAlpha, previousBeta), "300", "PUBLISHING", 1);
        var alpha = intent(previousAlpha, "300", 201L, false);
        var beta = intent(previousBeta, "300", null, false);
        f.currentIntents(alpha, beta);
        var oldTask = task("300", "PUBLISHING", 1);
        when(f.tasks.findForUpdateByChangeId("300")).thenReturn(Optional.of(oldTask));
        when(f.management.updateTask(eq(oldTask), eq("SUPERSEDED"), any(), isNull(), eq(UTC_NOW))).thenReturn(true);

        var result = f.service.publish(request("301", 3L), "caller");

        assertThat(result.getTargetVersion()).isEqualTo(4L);
        assertThat(f.validatedCodes).containsExactly("alpha");
        var order = inOrder(f.items, f.management, f.outbox);
        order.verify(f.management).lockIntents(ENV);
        order.verify(f.management).advanceIntentFence(alpha, false);
        order.verify(f.management).advanceIntentFence(beta, true);
        order.verify(f.management).updateTask(eq(oldTask), eq("SUPERSEDED"), any(), isNull(), eq(UTC_NOW));
        order.verify(f.management).changeDesiredState(priorDesired, "SUPERSEDED", 1);
        order.verify(f.management).acceptDesired(any());
        order.verify(f.items).advancePublishedVersion(CONFIG_PUBLIC_ID, 2L, 4L, UTC_NOW);
        order.verify(f.outbox, times(2)).enqueue(any());
    }

    @Test
    void retryUsesSameRevisionAndRestartsOnlyFailedStepsBeforeAnyHint() {
        var doc = document(adopt("alpha", "201", true), adopt("bravo", "202", true));
        var f = new Fixture(doc);
        var desired = f.currentDesired(doc, "300", "FAILED", 1);
        var failed = task("300", "FAILED", 1);
        when(f.tasks.findByChangeId("300")).thenReturn(Optional.of(task("300", "FAILED", 1)));
        when(f.tasks.findForUpdateByChangeId("300")).thenReturn(Optional.of(failed));
        when(f.management.retryTask(failed, UTC_NOW)).thenReturn(true);
        var goodIdentity = new DdcTenantIngressStepBO(1L, "300", "alpha", "IDENTITY", "a".repeat(64),
                "SUCCEEDED", "{}", null, 1L);
        var pendingAuthorization = new DdcTenantIngressStepBO(2L, "300", "alpha", "AUTHORIZATION", "b".repeat(64),
                "PENDING", null, null, 0L);
        var failedAuthorization = new DdcTenantIngressStepBO(3L, "300", "bravo", "AUTHORIZATION", "c".repeat(64),
                "FAILED", null, "TENANT_INGRESS_OWNER_UNAVAILABLE", 1L);
        when(f.management.steps("300")).thenReturn(List.of(goodIdentity, pendingAuthorization, failedAuthorization));
        when(f.management.beginStep("300", "bravo", "AUTHORIZATION", failedAuthorization.requestDigest()))
                .thenAnswer(call -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                    return new DdcTenantIngressStepBO(3L, "300", "bravo", "AUTHORIZATION",
                            failedAuthorization.requestDigest(), "PENDING", null, null, 2L);
                });

        var retry = f.service.retry("300", "caller");

        assertThat(retry.getTargetVersion()).isEqualTo(2L);
        assertThat(retry.getAttemptCount()).isEqualTo(2);
        assertThat(retry.getStatus()).isEqualTo("PUBLISHING");
        var order = inOrder(f.management, f.outbox);
        order.verify(f.management).retryTask(failed, UTC_NOW);
        order.verify(f.management).changeDesiredState(desired, "PUBLISHING", 2);
        order.verify(f.management).beginStep("300", "bravo", "AUTHORIZATION", failedAuthorization.requestDigest());
        order.verify(f.outbox, times(2)).enqueue(any());
        verify(f.management, times(1)).beginStep(any(), any(), any(), any());
        assertThat(f.messages.getFirst().messageId())
                .isEqualTo(DdcTenantIngressChangedEvent.eventId(OWNER, "300", 2, "alpha"))
                .isNotEqualTo(DdcTenantIngressChangedEvent.eventId(OWNER, "300", 1, "alpha"));
        verifyNoInteractions(f.ownerClient, f.versions);
        verify(f.management, never()).acceptDesired(any());
        verify(f.items, never()).advancePublishedVersion(any(), any(), any(), any());
    }

    @Test
    void currentCatalogGateContinuesBothBindingsWithoutAdvancingAttempt() {
        var f = catalogFixture(GATE_EXPIRY, PROFILE);

        var resumed = f.service.retry("300", "caller");
        var duplicate = f.service.retry("300", "caller");

        assertThat(resumed.getStatus()).isEqualTo("PUBLISHING");
        assertThat(resumed.getAttemptCount()).isEqualTo(1);
        assertThat(duplicate.getAttemptCount()).isEqualTo(1);
        assertThat(f.messages).extracting(OutboxMessage::destination).containsExactly("test/test1", "test/test2");
        assertThat(f.messages).extracting(OutboxMessage::messageId).containsExactly(
                DdcTenantIngressChangedEvent.catalogContinuationId(OWNER, "300", 2, 1, "test1"),
                DdcTenantIngressChangedEvent.catalogContinuationId(OWNER, "300", 2, 1, "test2"));
        verify(f.management, times(2)).completeStep(any(), any());
        verify(f.management, never()).retryTask(any(), any());
        verify(f.management, never()).changeDesiredState(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void replayAfterRouteSuccessReturnsTheOriginalCatalogReleaseReceiptWithoutWrites() {
        var f = catalogFixture(GATE_EXPIRY, PROFILE);
        var released = f.service.retry("300", "caller");
        var current = f.tasks.findByChangeId("300").orElseThrow();
        current.setStatus("SUCCESS").setAckCount(2).setVersion(current.getVersion() + 1);
        f.currentDesired(document(create("test1", true, DdcTenantIngressCatalogGate.FULL_APPLICATIONS),
                create("test2", true, DdcTenantIngressCatalogGate.FULL_APPLICATIONS)), "300", "SUCCESS", 1);

        var replay = f.service.retry("300", "caller");
        assertThat(replay).usingRecursiveComparison().isEqualTo(released);
        assertThat(current.getStatus()).isEqualTo("SUCCESS");
        assertThat(current.getAckCount()).isEqualTo(2);
        assertThat(f.messages).hasSize(2);
        verify(f.management, times(2)).completeStep(any(), any());
        verify(f.management, times(1)).updateTask(any(), any(), any(), any(), any());
    }

    @Test
    void currentCatalogContinuesTheEnabledBindingWhenTheOtherPilotIsDisabled() {
        var doc = document(create("test1", false, DdcTenantIngressCatalogGate.FULL_APPLICATIONS),
                create("test2", true, DdcTenantIngressCatalogGate.FULL_APPLICATIONS));
        var f = catalogFixture(doc, GATE_EXPIRY, PROFILE);

        var released = f.service.retry("300", "caller");
        var replay = f.service.retry("300", "caller");

        assertThat(released.getAttemptCount()).isEqualTo(1);
        assertThat(replay).usingRecursiveComparison().isEqualTo(released);
        assertThat(f.messages).extracting(OutboxMessage::messageId)
                .containsExactly(DdcTenantIngressChangedEvent.catalogContinuationId(OWNER, "300", 2, 1, "test2"));
        verify(f.management, never()).step("300", "test1", "CATALOG_GATE");
        verify(f.management, times(1)).completeStep(any(), any());
    }

    @Test
    void expiredMismatchedAndUnconfiguredCatalogGatesCauseNoWrites() {
        for (var f : List.of(catalogFixture(NOW, PROFILE), catalogFixture(GATE_EXPIRY.plusSeconds(1), PROFILE),
                catalogFixture(GATE_EXPIRY, null))) {
            assertThatThrownBy(() -> f.service.retry("300", "caller")).hasMessage("TENANT_INGRESS_CATALOG_GATE_CONFLICT");
            verifyNoInteractions(f.outbox);
            verify(f.management, never()).completeStep(any(), any());
            verify(f.management, never()).updateTask(any(), any(), any(), any(), any());
        }
    }

    @Test
    void catalogContinuationWithUnknownCommitReadsBothDurableGateReceipts() {
        var f = catalogFixture(GATE_EXPIRY, PROFILE);
        f.uncertainTransaction = 2;
        var committed = f.tasks.findByChangeId("300");
        when(f.recovery.findCommitted("300")).thenReturn(committed);

        assertThat(f.service.retry("300", "caller").getAttemptCount()).isEqualTo(1);
        assertThat(f.messages).hasSize(2);
        verify(f.recovery).findCommitted("300");
        verify(f.management, times(2)).completeStep(any(), any());
    }

    @Test
    void protectedCatalogPropertiesBindBothPhasesAndRejectAnIncompleteAllowlist() {
        String prefix = DdcTenantIngressProvisioningProperties.PREFIX;
        var source = new MapConfigurationPropertySource();
        source.put(prefix + ".enabled", "true");
        source.put(prefix + ".portal-environment", "ui");
        source.put(prefix + ".permission-namespace", "default");
        source.put(prefix + ".permission-environment", "test");
        bindEndpoint(source, prefix + ".identity-endpoint", DdcTenantIngressProvisioningProperties.IDENTITY_EXECUTE);
        bindEndpoint(source, prefix + ".authorization-endpoint", DdcTenantIngressProvisioningProperties.AUTHORIZATION_EXECUTE);
        source.put(prefix + ".catalog-gated-bindings", "test1,test2");
        source.put(prefix + ".catalog-gate-expires-at", GATE_EXPIRY.toString());
        var binder = new Binder(source);
        var type = Bindable.of(DdcTenantIngressProvisioningProperties.class);
        var waiting = binder.bind(prefix, type).get();
        assertThat(waiting.catalogGatedBindings()).containsExactlyInAnyOrder("test1", "test2");
        assertThat(waiting.catalogGateExpiresAt()).isEqualTo(GATE_EXPIRY);
        assertThat(waiting.authorizationPolicyProfileDigest()).isNull();
        source.put(prefix + ".authorization-policy-profile-digest", PROFILE);
        assertThat(binder.bind(prefix, type).get().authorizationPolicyProfileDigest()).isEqualTo(PROFILE);
        source.put(prefix + ".catalog-gated-bindings", "test1");
        assertThatThrownBy(() -> binder.bind(prefix, type)).hasRootCauseMessage("Invalid tenant ingress provisioning configuration");
    }

    private static void bindEndpoint(MapConfigurationPropertySource source, String prefix, String path) {
        source.put(prefix + ".url", "https://owner.example.test:18443" + path);
        source.put(prefix + ".registration-id", "owner-fixture");
        source.put(prefix + ".app-id", "tianshu");
        source.put(prefix + ".issuer", "https://idp.example.test/platform");
        source.put(prefix + ".audience", "https://owner.example.test/api");
        source.put(prefix + ".context", "PLATFORM");
    }

    private static Fixture catalogFixture(Instant configuredExpiry, String profile) {
        var doc = document(create("test1", true, DdcTenantIngressCatalogGate.FULL_APPLICATIONS),
                create("test2", true, DdcTenantIngressCatalogGate.FULL_APPLICATIONS));
        return catalogFixture(doc, configuredExpiry, profile);
    }

    private static Fixture catalogFixture(DdcTenantIngressDocumentBO doc, Instant configuredExpiry, String profile) {
        var f = new Fixture(doc, gateProperties(Set.of("test1", "test2"), configuredExpiry, profile));
        f.currentDesired(doc, "300", "PUBLISHING", 1);
        var waiting = task("300", "PUBLISHING", 1);
        ((ObjectNode) waiting.getPlatformEvidence()).put("phase", "WAITING_CATALOG");
        when(f.tasks.findByChangeId("300")).thenReturn(Optional.of(waiting));
        when(f.tasks.findForUpdateByChangeId("300")).thenReturn(Optional.of(waiting));
        var commands = new DdcTenantIngressProvisionCommandFactory(MAPPER);
        var steps = new HashMap<String, DdcTenantIngressStepBO>();
        var intents = new ArrayList<DdcTenantIngressIntentBO>();
        for (int index = 0; index < doc.tenants().size(); index++) {
            var tenant = doc.tenants().get(index);
            var command = commands.current(doc, tenant, "300", 2, "300");
            String digest = commands.digest(command);
            intents.add(new DdcTenantIngressIntentBO(index + 1L, ENV, command.bindingCode(), command.host(), command.authHost(),
                    command.mode(), null, command.initialAdminSubject(), 201L + index, "300", 2, digest,
                    commands.canonical(command), 1, false, 0));
            if (!tenant.enabled()) continue;
            var clients = new DdcTenantIngressStepBO(3 + index, "300", tenant.code(), "CLIENTS", digest, "SUCCEEDED", "{}", null, 1);
            when(f.management.step("300", tenant.code(), "CLIENTS")).thenReturn(Optional.of(clients));
            var gate = new DdcTenantIngressStepBO(5 + index, "300", tenant.code(), "CATALOG_GATE",
                    DdcTenantIngressCatalogGate.requestDigest(CODEC, digest, GATE_EXPIRY), "PENDING", null, null, 0);
            steps.put(gate.code(), gate);
            when(f.management.step("300", tenant.code(), "CATALOG_GATE")).thenAnswer(call -> Optional.of(steps.get(tenant.code())));
        }
        when(f.management.lockIntents(ENV)).thenReturn(intents);
        when(f.management.completeStep(any(), any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            DdcTenantIngressStepBO step = call.getArgument(0);
            var completed = new DdcTenantIngressStepBO(step.id(), step.changeId(), step.code(), step.step(), step.requestDigest(),
                    "SUCCEEDED", call.getArgument(1), null, step.version() + 1);
            steps.put(step.code(), completed);
            return completed;
        });
        when(f.management.updateTask(eq(waiting), eq("PUBLISHING"), any(), isNull(), any())).thenReturn(true);
        return f;
    }

    static DdcTenantIngressProvisioningProperties gateProperties(Set<String> codes, Instant expiry, String digest) {
        return new DdcTenantIngressProvisioningProperties(true,
                gateEndpoint(DdcTenantIngressProvisioningProperties.IDENTITY_EXECUTE),
                gateEndpoint(DdcTenantIngressProvisioningProperties.AUTHORIZATION_EXECUTE), "ui", "default", "test", Map.of(),
                codes, expiry, digest);
    }

    private static EndpointBO gateEndpoint(String path) {
        return new EndpointBO(URI.create("https://owner.example.test" + path), "owner-fixture", "tianshu",
                URI.create("https://identity.example.test/platform"), URI.create("https://owner.example.test/api"),
                ServiceTokenContext.PLATFORM, null);
    }

    @Test
    void committedReplayChecksCurrentHeadDigestAndTimeoutWithoutRepublishing() {
        var doc = document(adopt("alpha", "201", true));
        var f = new Fixture(doc);
        f.currentDesired(doc, "300", "PUBLISHING", 1);
        when(f.tasks.findByChangeId("300")).thenReturn(Optional.of(task("300", "PUBLISHING", 1)));

        assertThat(f.service.publish(request("300", 1L), "caller").getTargetVersion()).isEqualTo(2L);
        var mismatched = request("300", 1L);
        mismatched.setTimeoutMs(777L);
        assertThatThrownBy(() -> f.service.publish(mismatched, "caller")).hasMessage("TENANT_INGRESS_CHANGE_ID_CONFLICT");
        verifyNoInteractions(f.ownerClient, f.outbox, f.versions);
    }

    @Test
    void ambiguousCommitRecoversOnlyTheExactCurrentOutcome() {
        var f = new Fixture(document(adopt("alpha", "201", true)));
        f.uncertainTransaction = 2;
        when(f.recovery.findCommitted("301")).thenAnswer(call -> Optional.of(f.committedTask));

        var outcome = f.service.publish(request("301", 1L), "caller");

        assertThat(outcome.getTargetVersion()).isEqualTo(2L);
        assertThat(f.messages).hasSize(1);
        verify(f.recovery).findCommitted("301");
        verify(f.management).acceptDesired(any());
    }

    @Test
    void outboxRejectionFailsTheCommandWithoutAttemptingCommittedReplay() {
        var f = new Fixture(document(adopt("alpha", "201", true)));
        doThrow(new OutboxValidationException("fixture enqueue rejected")).when(f.outbox).enqueue(any());

        assertThatThrownBy(() -> f.service.publish(request("301", 1L), "caller"))
                .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> assertThat(failure.status()).isEqualTo(503))
                .hasMessage("TENANT_INGRESS_PUBLICATION_UNAVAILABLE");
        verifyNoInteractions(f.recovery);
    }

    @Test
    void eventConstraintsRejectInvalidIdsSchemaEnvironmentCodeRevisionAndTime() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            String id = DdcTenantIngressChangedEvent.eventId(OWNER, "301", 1, "alpha");
            var valid = new DdcTenantIngressChangedEvent(id, 1, ENV, "alpha", Long.toString(Long.MAX_VALUE), NOW);
            assertThat(validator.validate(valid)).isEmpty();

            var invalid = new DdcTenantIngressChangedEvent("short", 2, "production", "auth-alpha",
                    "9223372036854775808", null);
            assertThat(validator.validate(invalid).stream().map(violation -> violation.getPropertyPath().toString()))
                    .containsExactlyInAnyOrder("eventId", "schemaVersion", "environment",
                            "bindingCode", "desiredRevision", "occurredAt");
        }
    }

    @Test
    void acceptedReaderRejectsCorruptionNoncanonicalBytesAndUnknownFields() {
        var doc = document(adopt("alpha", "201", true));
        var f = new Fixture(doc);
        var accepted = f.currentDesired(doc, "301", "PUBLISHING", 1);
        var schema = new DdcTenantIngressSchemaConfiguration().ddcTenantIngressDraft07Schema(MAPPER);
        var reader = new DdcTenantIngressAcceptedMaterialReader(CODEC, new DdcTenantIngressDocumentValidator(schema, CODEC));
        assertThat(reader.read(accepted)).isEqualTo(doc);

        var corrupt = withMaterial(accepted, accepted.material(), "0".repeat(64));
        var noncanonical = withMaterial(accepted, accepted.material() + "\n", accepted.digest());
        var foreignEnvelope = (ObjectNode) DdcConfigCanonicalJson.parse(accepted.material().getBytes(StandardCharsets.UTF_8));
        foreignEnvelope.put("unrecognized", "value");
        var foreignField = withMaterial(accepted, new String(CODEC.canonicalBytes(foreignEnvelope), StandardCharsets.UTF_8),
                CODEC.digest(foreignEnvelope));
        foreignEnvelope.remove("unrecognized");
        ((ObjectNode) foreignEnvelope.path("document").path("tenantIngress").path("tenants").get(0))
                .put("unrecognized", "value");
        var foreignDocument = withMaterial(accepted, new String(CODEC.canonicalBytes(foreignEnvelope), StandardCharsets.UTF_8),
                CODEC.digest(foreignEnvelope));

        for (var invalid : List.of(corrupt, noncanonical, foreignField, foreignDocument)) {
            assertThatThrownBy(() -> reader.read(invalid))
                    .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> assertThat(failure.status()).isEqualTo(503))
                    .hasMessage("TENANT_INGRESS_ACCEPTED_MATERIAL_UNAVAILABLE");
        }
    }

    private static DdcTenantIngressDesiredBO withMaterial(DdcTenantIngressDesiredBO desired, String material, String digest) {
        return new DdcTenantIngressDesiredBO(desired.id(), desired.configItemId(), desired.revision(), desired.changeId(),
                material, digest, desired.state(), desired.attempt(), desired.version());
    }

    private static TenantBO adopt(String code, String id, boolean enabled, String... applications) {
        List<String> apps = applications.length == 0 ? List.of("portal") : List.of(applications);
        return new TenantBO(code, code, code + "." + DOMAIN, enabled, new ProvisioningBO("adopt", null, id), apps);
    }

    private static TenantBO create(String code, boolean enabled, List<String> applications) {
        return new TenantBO(code, code, code + "." + DOMAIN, enabled,
                new ProvisioningBO("create", "verified-admin", null), applications);
    }

    private static DdcTenantIngressDocumentBO document(TenantBO... tenants) {
        var root = JSON.objectNode();
        var ingress = root.putObject("tenantIngress").put("schemaVersion", 1).put("environment", ENV)
                .put("domainSuffix", DOMAIN);
        var entries = ingress.putArray("tenants");
        for (TenantBO tenant : tenants) {
            var entry = entries.addObject().put("code", tenant.code()).put("name", tenant.name())
                    .put("hostname", tenant.hostname()).put("enabled", tenant.enabled());
            var provisioning = entry.putObject("provisioning").put("mode", tenant.provisioning().mode());
            if ("create".equals(tenant.provisioning().mode())) {
                provisioning.put("initialAdminSubject", tenant.provisioning().initialAdminSubject());
            } else {
                provisioning.put("identityTenantId", tenant.provisioning().identityTenantId());
            }
            tenant.applications().forEach(entry.putArray("applications")::add);
        }
        return new DdcTenantIngressDocumentBO(ENV, DOMAIN, List.of(tenants),
                new String(CODEC.canonicalBytes(root), StandardCharsets.UTF_8), CODEC.digest(root));
    }

    private static DdcTenantIngressIntentBO intent(TenantBO tenant, String origin, Long identity, boolean revoked) {
        return new DdcTenantIngressIntentBO(1, ENV, tenant.code(), tenant.hostname(), "auth-" + tenant.hostname(),
                "adopt", Long.valueOf(tenant.provisioning().identityTenantId()), null, identity, origin, 2,
                "frozen-digest", "frozen-command", 1, revoked, 0);
    }

    private static DdcPublishRequest request(String change, long expected) {
        var request = new DdcPublishRequest();
        request.setChangeId(change);
        request.setBizCode(BIZ_CODE);
        request.setEnv(ENV);
        request.setAppCode(APP_CODE);
        request.setFormat(FORMAT);
        request.setResourceName(RESOURCE_NAME);
        request.setExpectedVersion(expected);
        request.setContent(BODY);
        return request;
    }

    private static DdcPublishTaskBO task(String change, String state, int attempt) {
        var evidence = JSON.objectNode().put("schemaVersion", 1).put("kind", "TENANT_INGRESS").put("phase", "PROVISIONING");
        evidence.putArray("targets");
        return DdcPublishTaskBO.builder().id(400L).tenantId(OWNER).changeId(change).bizCode(BIZ_CODE).env(ENV)
                .appCode(APP_CODE).namespace(NAMESPACE_CODE).resourceName(RESOURCE_NAME).configId(CONFIG_PUBLIC_ID)
                .configItemId(CONFIG).targetVersion(2L).attemptCount(attempt).version(1L).status(state)
                .timeoutMs(new DdcAdminProperties().getPublish().getDefaultTimeoutMs()).platformEvidence(evidence)
                .resourceChecksum(DdcChecksum.resource(RESOURCE_NAME, FORMAT, BODY)).build();
    }

    private static DdcConfigItemBO item() {
        return DdcConfigItemBO.builder().id(CONFIG).publicId(CONFIG_PUBLIC_ID).tenantId(OWNER).bizCode(BIZ_CODE).env(ENV)
                .appCode(APP_CODE).resourceName(RESOURCE_NAME).namespace(NAMESPACE_CODE).format(FORMAT).currentVersion(1L)
                .content("draft").deleted(false).enabled(true).build();
    }

    private static final class Fixture {
        private final DdcTenantIngressAccessPolicy access = mock(DdcTenantIngressAccessPolicy.class);
        private final DdcConfigItemRepository items = mock(DdcConfigItemRepository.class);
        private final DdcConfigVersionRepository versions = mock(DdcConfigVersionRepository.class);
        private final DdcPublishTaskRepository tasks = mock(DdcPublishTaskRepository.class);
        private final DdcTenantIngressManagementRepository management = mock(DdcTenantIngressManagementRepository.class);
        private final DdcTenantIngressDocumentValidator parser = mock(DdcTenantIngressDocumentValidator.class);
        private final DdcTenantIngressAcceptedMaterialReader materials = mock(DdcTenantIngressAcceptedMaterialReader.class);
        private final DdcTenantIngressProvisioningClient ownerClient = mock(DdcTenantIngressProvisioningClient.class);
        private final TransactionalOutbox outbox = mock(TransactionalOutbox.class);
        private final PublishFailureRecorder recovery = mock(PublishFailureRecorder.class);
        private final TransactionTemplate transaction = mock(TransactionTemplate.class);
        private final List<OutboxMessage> messages = new ArrayList<>();
        private final List<String> validatedCodes = new ArrayList<>();
        private final DdcConfigItemBO config = item();
        private DdcTenantIngressDesiredBO committedDesired;
        private DdcPublishTaskBO committedTask;
        private int transactionCount;
        private int uncertainTransaction;
        private final DdcTenantIngressPublicationService service;

        Fixture(DdcTenantIngressDocumentBO offered) {
            this(offered, new DdcTenantIngressProvisioningProperties(false, null, null, null, null, null, Map.of()));
        }

        Fixture(DdcTenantIngressDocumentBO offered, DdcTenantIngressProvisioningProperties properties) {
            var beans = new StaticListableBeanFactory(Map.of("owner", ownerClient));
            service = new DdcTenantIngressPublicationService(access, items, versions, tasks, management, parser, materials, CODEC,
                    new DdcTenantIngressProvisionCommandFactory(MAPPER), beans.getBeanProvider(DdcTenantIngressProvisioningClient.class),
                    outbox, mock(OperationLogRecorder.class), recovery, new DdcAdminProperties(), transaction, Clock.fixed(NOW, ZoneOffset.UTC),
                    properties);
            when(access.requireControlOwner(any())).thenReturn(new DdcTenantContextDTO(OWNER, "identity-owner", "verified"));
            when(parser.parse(BODY)).thenReturn(offered);
            when(transaction.execute(any())).thenAnswer(call -> {
                transactionCount++;
                TransactionSynchronizationManager.setActualTransactionActive(true);
                try {
                    var result = call.<TransactionCallback<?>>getArgument(0).doInTransaction(new SimpleTransactionStatus());
                    if (uncertainTransaction == transactionCount) throw new TransactionSystemException("test commit unknown");
                    return result;
                } finally {
                    TransactionSynchronizationManager.setActualTransactionActive(false);
                }
            });
            when(ownerClient.validateIdentity(any())).thenAnswer(call -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                validatedCodes.add(call.<DdcTenantIngressProvisionCommandBO>getArgument(0).bindingCode());
                return "{}";
            });
            when(outbox.enqueue(any())).thenAnswer(call -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                messages.add(call.getArgument(0));
                return null;
            });
            when(items.findForPublishByBizCodeAndEnvAndAppCodeAndResourceName(BIZ_CODE, ENV, APP_CODE, RESOURCE_NAME))
                    .thenReturn(Optional.of(config));
            when(items.findByBizCodeAndEnvAndAppCodeAndResourceName(BIZ_CODE, ENV, APP_CODE, RESOURCE_NAME))
                    .thenReturn(Optional.of(config));
            when(items.advancePublishedVersion(eq(CONFIG_PUBLIC_ID), nullable(Long.class),
                    any(), eq(UTC_NOW))).thenAnswer(call -> {
                config.setPublishedVersion(call.getArgument(2));
                return 1;
            });
            when(management.reserveIntent(any())).thenAnswer(call -> {
                ReserveIntentCommand c = call.getArgument(0);
                return new DdcTenantIngressIntentBO(19L, c.environment(), c.code(), c.host(), c.authHost(), c.mode(),
                        c.requestedAdoptId(), c.initialAdminSubject(), null, c.originChangeId(), c.originRevision(),
                        c.originDigest(), c.originDefinition(), 1, false, 0);
            });
            when(management.acceptDesired(any())).thenAnswer(call -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                AcceptDesiredCommand c = call.getArgument(0);
                committedDesired = new DdcTenantIngressDesiredBO(21L, c.configItemId(), c.revision(), c.changeId(),
                        c.material(), c.digest(), "PUBLISHING", 1, 0);
                return committedDesired;
            });
            when(management.desired(eq(CONFIG), anyLong())).thenAnswer(call ->
                    Optional.ofNullable(committedDesired).filter(desired -> desired.revision() == call.<Long>getArgument(1)));
            when(materials.read(any())).thenReturn(offered);
            when(tasks.insert(any())).thenAnswer(call -> {
                committedTask = call.<DdcPublishTaskBO>getArgument(0).setId(400L).setVersion(0L);
                return committedTask;
            });
        }

        DdcTenantIngressDesiredBO currentDesired(DdcTenantIngressDocumentBO doc, String change, String state, int attempt) {
            var envelope = JSON.objectNode().put("schemaVersion", 1).put("kind", "TENANT_INGRESS_DESIRED");
            envelope.set("document", DdcConfigCanonicalJson.parse(doc.canonicalJson().getBytes(StandardCharsets.UTF_8)));
            config.setPublishedVersion(2L).setCurrentVersion(3L);
            var desired = new DdcTenantIngressDesiredBO(21L, CONFIG, 2L, change,
                    new String(CODEC.canonicalBytes(envelope), StandardCharsets.UTF_8), CODEC.digest(envelope), state, attempt, 0);
            committedDesired = desired;
            when(materials.read(desired)).thenReturn(doc);
            return desired;
        }

        void currentIntents(DdcTenantIngressIntentBO... intents) {
            when(management.intents(ENV)).thenReturn(List.of(intents));
            when(management.lockIntents(ENV)).thenReturn(List.of(intents));
        }
    }
}
