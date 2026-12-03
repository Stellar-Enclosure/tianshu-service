package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.model.bo.*;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.repository.*;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressControlProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import top.egon.cola.component.outbox.api.TransactionalOutbox;
import top.egon.cola.component.outbox.api.OutboxMessage;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Current-head fenced, durable owner step pipeline. External calls never hold a local SQL transaction. */
@Slf4j
@Service("ddcTenantIngressProvisioningService")
@ConditionalOnProperty(name = DdcTenantIngressProvisioningProperties.PREFIX + ".enabled", havingValue = "true")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressProvisioningService {
    @Qualifier("ddcConfigItemRepository") private final DdcConfigItemRepository items;
    @Qualifier("ddcPublishTaskRepository") private final DdcPublishTaskRepository tasks;
    @Qualifier("ddcTenantIngressManagementRepository") private final DdcTenantIngressManagementRepository management;
    @Qualifier("ddcTenantIngressProvisionCommandFactory") private final DdcTenantIngressProvisionCommandFactory commands;
    @Qualifier("ddcTenantIngressProvisioningClient") private final DdcTenantIngressProvisioningClient client;
    @Qualifier("ddcTenantIngressOwnerReceiptCodec") private final DdcTenantIngressOwnerReceiptCodec receipts;
    @Qualifier("ddcTenantIngressMaterialFactory") private final DdcTenantIngressMaterialFactory materials;
    @Qualifier("ddcTenantIngressAcceptedMaterialReader") private final DdcTenantIngressAcceptedMaterialReader accepted;
    @Qualifier("ddcNativeRolloutTransactionTemplate") private final TransactionTemplate transactions;
    @Qualifier("jacksonObjectMapper") private final ObjectMapper json;
    @Qualifier("ddcTenantIngressInputMaterialCodec") private final TenantIngressMaterialCodec codec;
    @Qualifier("ddcPublishClock") private final Clock clock;
    @Qualifier("ddcTenantRegistry") private final DdcTenantRegistry tenants;
    private final DdcTenantIngressControlProperties control;
    @Qualifier("transactionalOutbox") private final TransactionalOutbox outbox;
    private final DdcTenantIngressProvisioningProperties properties;

    public boolean reconcile(DdcTenantIngressChangedEvent event) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("TENANT_INGRESS_EXTERNAL_TRANSACTION_FORBIDDEN");
        }
        var current = current(event);
        if (current == null) return false;
        // Known business failure is not a technical delivery retry. Only the explicit retry Command advances attempt.
        if (current.failedCode()) return true;
        var command = commands.current(current.document(), current.tenant(), current.desired().changeId(),
                current.desired().revision(), current.intent().originChangeId());
        try {
            if (!current.tenant().enabled()) {
                local(event, "DISABLED_LOCAL", command, null);
                return true;
            }
            if (DdcTenantIngressCatalogGate.applies(properties, command.bindingCode(), command.mode())
                    && !DdcTenantIngressCatalogGate.open(properties, clock.instant())) return true;
            if (!command.changeId().equals(command.originChangeId())) {
                var origin = commands.origin(current.intent());
                remote(event, "ORIGIN_IDENTITY", origin, () -> {
                    String result = client.executeIdentity(origin, "IDENTITY");
                    receipts.readIdentity(origin, result, "IDENTITY");
                    return result;
                });
            }
            String identityReceipt = remote(event, "IDENTITY", command, () -> {
                String result = client.executeIdentity(command, "IDENTITY");
                receipts.readIdentity(command, result, "IDENTITY");
                return result;
            });
            var identity = receipts.readIdentity(command, identityReceipt, "IDENTITY");
            attach(event, Long.parseLong(identity.identityTenantId()));
            String clientReceipt = remote(event, "CLIENTS", command, () -> {
                String result = client.executeIdentity(command, "CLIENTS");
                var proof = receipts.readIdentity(command, result, "CLIENTS");
                if (!identity.equals(proof)) throw conflict();
                return result;
            });
            var gate = catalogGate(event, command);
            if (!gate.mayAuthorize()) return true;
            String profileDigest = gate.policyProfileDigest();
            if (profileDigest == null) {
                remote(event, "AUTHORIZATION", command, () -> client.executeAuthorization(command,
                        identity.identityTenantId(), identity.adminSubject()));
            } else {
                remote(event, "AUTHORIZATION", DdcTenantIngressCatalogGate.authorizationDigest(codec, commands.digest(command), profileDigest),
                        () -> client.executeAuthorization(command, identity.identityTenantId(), identity.adminSubject(), profileDigest),
                        result -> receipts.readAuthorization(result, command, identity.identityTenantId(), profileDigest));
            }
            // Material computation and its strict decode occur outside the short persistence transaction too.
            var material = materials.prepared(Long.toString(current.desired().revision()), current.document(),
                    current.tenant(), Long.parseLong(identity.identityTenantId()), clientReceipt);
            local(event, "READY", command, new String(codec.canonicalBytes(material), StandardCharsets.UTF_8));
            return true;
        } catch (OwnerFailure recorded) {
            return true;
        } catch (StaleDelivery ignored) {
            return false;
        }
    }

    private String remote(DdcTenantIngressChangedEvent event, String name, DdcTenantIngressProvisionCommandBO command,
            Supplier<String> action) {
        return remote(event, name, commands.digest(command), action, ignored -> { });
    }

    private String remote(DdcTenantIngressChangedEvent event, String name, String requestDigest, Supplier<String> action,
            Consumer<String> verifyStoredResult) {
        var pending = required(withCurrent(event, (task, desired) -> {
            // Another code may fail during an in-flight callback. It may finish, but a known failure cannot restart.
            var existing = management.step(desired.changeId(), event.bindingCode(), name).orElse(null);
            if ("FAILED".equals(task.getStatus()) && existing != null && "FAILED".equals(existing.state())) throw new StaleDelivery();
            return management.beginStep(desired.changeId(), event.bindingCode(), name, requestDigest);
        }));
        if ("SUCCEEDED".equals(pending.state())) {
            verifyStoredResult.accept(pending.result());
            return pending.result();
        }
        final String result;
        try {
            result = Objects.requireNonNull(action.get(), "TENANT_INGRESS_EMPTY_OWNER_RECEIPT");
            verifyStoredResult.accept(result);
        } catch (DdcTenantIngressException failure) {
            recordFailure(event, name, failure.code());
            throw new OwnerFailure(); // failure was durably recorded; subsequent redelivery sees the failed code
        }
        return required(withCurrent(event, (task, desired) -> {
            var actual = management.step(desired.changeId(), event.bindingCode(), name).orElseThrow(StaleDelivery::new);
            if (!requestDigest.equals(actual.requestDigest())) throw conflict();
            if ("SUCCEEDED".equals(actual.state())) {
                if (!result.equals(actual.result())) throw conflict();
                return actual.result();
            }
            return management.completeStep(actual, result).result();
        }));
    }

    private CatalogGateResultBO catalogGate(DdcTenantIngressChangedEvent event, DdcTenantIngressProvisionCommandBO command) {
        return required(withCurrent(event, (task, desired) -> {
            var step = management.step(desired.changeId(), event.bindingCode(), DdcTenantIngressCatalogGate.STEP).orElse(null);
            boolean scoped = DdcTenantIngressCatalogGate.applies(properties, command.bindingCode(), command.mode());
            if (!scoped && step == null) return new CatalogGateResultBO(true, null);
            if (!scoped || !DdcTenantIngressCatalogGate.FULL_APPLICATIONS.equals(command.applications())) {
                throw DdcTenantIngressCatalogGate.conflict();
            }
            if (!DdcTenantIngressCatalogGate.open(properties, clock.instant())) return new CatalogGateResultBO(false, null);
            String digest = DdcTenantIngressCatalogGate.requestDigest(codec, commands.digest(command), properties.catalogGateExpiresAt());
            if (step == null) {
                management.beginStep(desired.changeId(), event.bindingCode(), DdcTenantIngressCatalogGate.STEP, digest);
                projectProgress(task, desired, null);
                return new CatalogGateResultBO(false, null);
            }
            if (!digest.equals(step.requestDigest())) throw DdcTenantIngressCatalogGate.conflict();
            if (DdcTenantIngressCatalogGate.pending(step)) return new CatalogGateResultBO(false, null);

            var release = DdcTenantIngressCatalogGate.readRelease(codec, step, task.getTenantId(), desired.revision());
            if (!release.policyProfileDigest().equals(properties.authorizationPolicyProfileDigest()) || release.attempt() > desired.attempt()) {
                throw DdcTenantIngressCatalogGate.conflict();
            }
            // An explicit FAILED retry keeps successful prerequisites but receives a new normal attempt event.
            boolean mayAuthorize = event.eventId().equals(release.eventId())
                    || desired.attempt() > release.attempt() && event.eventId().equals(DdcTenantIngressChangedEvent.eventId(
                            task.getTenantId(), desired.changeId(), desired.attempt(), event.bindingCode()));
            return new CatalogGateResultBO(mayAuthorize, release.policyProfileDigest());
        }));
    }

    private void attach(DdcTenantIngressChangedEvent event, long identity) {
        required(withCurrent(event, (task, desired) -> {
            management.attachIdentity(intent(event), identity);
            return Boolean.TRUE;
        }));
    }

    private void local(DdcTenantIngressChangedEvent event, String name, DdcTenantIngressProvisionCommandBO command, String material) {
        required(withCurrent(event, (task, desired) -> {
            var step = management.beginStep(desired.changeId(), event.bindingCode(), name, commands.digest(command));
            if (!"SUCCEEDED".equals(step.state())) {
                var result = json.createObjectNode().put("state", name.equals("READY") ? "PREPARED" : "DISABLED_LOCAL");
                if (material != null) {
                    var tree = top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson.parse(material.getBytes(StandardCharsets.UTF_8));
                    String digest = codec.digest(tree);
                    management.sealSnapshot(intent(event), desired, material, digest);
                    result.put("digest", digest);
                    String id = preparedEventId(task.getTenantId(), desired.changeId(), desired.attempt(), event.bindingCode());
                    var hint = new DdcTenantIngressChangedEvent(id, 1, event.environment(), event.bindingCode(),
                            Long.toString(desired.revision()), clock.instant());
                    String channel = DdcTenantIngressChangedEvent.CHANNEL;
                    outbox.enqueue(OutboxMessage.builder().messageId(id).idempotencyKey(id).channel(channel)
                            .destination(hint.environment() + "/" + hint.bindingCode()).payload(hint).contentType("application/json")
                            .schemaVersion("1").header("tenantId", task.getTenantId().toString()).header("eventType", channel).build());
                }
                management.completeStep(step, new String(codec.canonicalBytes(result), StandardCharsets.UTF_8));
            }
            projectProgress(task, desired, null);
            return Boolean.TRUE;
        }));
    }

    private void recordFailure(DdcTenantIngressChangedEvent event, String stepName, String code) {
        required(withCurrent(event, (task, desired) -> {
            var step = management.step(desired.changeId(), event.bindingCode(), stepName).orElseThrow(StaleDelivery::new);
            if ("SUCCEEDED".equals(step.state())) return Boolean.TRUE;
            management.failStep(step, safeCode(code));
            if (!"FAILED".equals(desired.state())) desired = management.changeDesiredState(desired, "FAILED", desired.attempt());
            projectProgress(task, desired, safeCode(code));
            return Boolean.TRUE;
        }));
    }

    private void projectProgress(DdcPublishTaskBO task, DdcTenantIngressDesiredBO desired, String failure) {
        var evidence = json.createObjectNode().put("schemaVersion", 1).put("kind", "TENANT_INGRESS").put("phase", "PROVISIONING");
        evidence.putArray("targets");
        var rows = management.steps(desired.changeId());
        boolean failed = false;
        boolean allReady = true;
        boolean waitingCatalog = false;
        for (var tenant : accepted.read(desired).tenants()) {
            var own = rows.stream().filter(row -> row.code().equals(tenant.code())).toList();
            var error = own.stream().filter(row -> "FAILED".equals(row.state())).findFirst().orElse(null);
            boolean prepared = own.stream().anyMatch(row -> "READY".equals(row.step()) && "SUCCEEDED".equals(row.state()));
            boolean disabled = own.stream().anyMatch(row -> "DISABLED_LOCAL".equals(row.step()) && "SUCCEEDED".equals(row.state()));

            failed |= error != null;
            allReady &= prepared || disabled;
            waitingCatalog |= own.stream().anyMatch(DdcTenantIngressCatalogGate::pending);
        }
        if (allReady) evidence.put("phase", "PREPARED");
        boolean taskFailed = failed || "FAILED".equals(task.getStatus());
        if (!taskFailed && waitingCatalog) evidence.put("phase", DdcTenantIngressCatalogGate.WAITING);
        String failureStage = taskFailed ? failure == null ? task.getFailureStage() : failure : null;
        if (!management.updateTask(task, taskFailed ? "FAILED" : "PUBLISHING", evidence, failureStage,
                LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))) throw new StaleDelivery();
    }

    private CurrentVO current(DdcTenantIngressChangedEvent event) {
        return withCurrent(event, (task, desired) -> {
            var document = accepted.read(desired);
            var tenant = document.tenants().stream().filter(row -> row.code().equals(event.bindingCode())).findFirst().orElse(null);
            if (tenant == null) return null;
            boolean failed = "FAILED".equals(task.getStatus()) && management.steps(desired.changeId()).stream()
                    .anyMatch(row -> row.code().equals(event.bindingCode()) && "FAILED".equals(row.state()));
            return new CurrentVO(desired, intent(event), document, tenant, failed);
        });
    }

    private DdcTenantIngressIntentBO intent(DdcTenantIngressChangedEvent event) {
        return management.lockIntents(event.environment()).stream().filter(row -> row.code().equals(event.bindingCode()))
                .findFirst().orElseThrow(StaleDelivery::new);
    }

    private <T> T withCurrent(DdcTenantIngressChangedEvent event, BiFunction<DdcPublishTaskBO, DdcTenantIngressDesiredBO, T> action) {
        if (event == null || !DdcTenantIngressAccessPolicy.ENV.equals(event.environment())) return null;
        var owner = tenants.requireByIdentityTenantId(control.controlOwnerIdentityTenantId().toString());
        if (!owner.getTenantId().toString().equals(MDC.get("tenantId"))
                || !("system:outbox:" + event.eventId()).equals(MDC.get("userId"))) return null;
        return transactions.execute(status -> {
            var item = items.findForPublishByBizCodeAndEnvAndAppCodeAndResourceName(DdcTenantIngressAccessPolicy.BIZ_CODE,
                    DdcTenantIngressAccessPolicy.ENV, DdcTenantIngressAccessPolicy.APP_CODE, DdcTenantIngressAccessPolicy.RESOURCE_NAME).orElse(null);
            if (item == null || !DdcTenantIngressAccessPolicy.isReservedDocument(item)
                    || !DdcTenantIngressAccessPolicy.NAMESPACE_CODE.equals(item.getNamespace())
                    || !DdcTenantIngressAccessPolicy.FORMAT.equals(item.getFormat())
                    || !Objects.equals(owner.getTenantId(), item.getTenantId()) || item.getPublishedVersion() == null
                    || !item.getPublishedVersion().toString().equals(event.desiredRevision())) return null;
            var desired = management.desired(item.getId(), item.getPublishedVersion()).orElse(null);
            if (desired == null || !List.of("PUBLISHING", "FAILED").contains(desired.state())) return null;
            var task = tasks.findForUpdateByChangeId(desired.changeId()).orElse(null);
            if (task == null || !isIngress(task) || !Objects.equals(task.getTenantId(), item.getTenantId())
                    || !Objects.equals(task.getConfigItemId(), item.getId()) || !Objects.equals(task.getConfigId(), item.getPublicId())
                    || !Objects.equals(task.getTargetVersion(), desired.revision()) || !Objects.equals(task.getAttemptCount(), desired.attempt())
                    || !List.of("PUBLISHING", "FAILED").contains(task.getStatus())
                    || DdcTenantIngressRoutePublicationService.ROUTE_GATE.equals(task.getFailureStage())
                    || !knownEvent(event, owner.getTenantId(), desired)) return null;
            return action.apply(task, desired);
        });
    }

    private boolean knownEvent(DdcTenantIngressChangedEvent event, long owner, DdcTenantIngressDesiredBO desired) {
        String code = event.bindingCode();
        String changeId = desired.changeId();
        int attempt = desired.attempt();
        if (DdcTenantIngressChangedEvent.eventId(owner, changeId, attempt, code).equals(event.eventId())
                || preparedEventId(owner, changeId, attempt, code).equals(event.eventId())) return true;
        if (!DdcTenantIngressChangedEvent.catalogContinuationId(owner, changeId, desired.revision(), attempt, code).equals(event.eventId())) {
            return false;
        }
        var step = management.step(changeId, code, DdcTenantIngressCatalogGate.STEP).orElse(null);
        return step != null && "SUCCEEDED".equals(step.state())
                && DdcTenantIngressCatalogGate.readRelease(codec, step, owner, desired.revision()).eventId().equals(event.eventId());
    }

    public static boolean isIngress(DdcPublishTaskBO task) {
        return task != null && DdcTenantIngressAccessPolicy.isReservedDocument(task)
                && DdcTenantIngressAccessPolicy.NAMESPACE_CODE.equals(task.getNamespace())
                && "ASYNC".equals(task.getPublishMode()) && task.getPlatformEvidence() != null
                && task.getPlatformEvidence().path("schemaVersion").isInt()
                && task.getPlatformEvidence().path("schemaVersion").intValue() == 1
                && "TENANT_INGRESS".equals(task.getPlatformEvidence().path("kind").textValue());
    }
    public static String preparedEventId(long owner, String changeId, int attempt, String code) {
        String base = DdcTenantIngressChangedEvent.eventId(owner, changeId, attempt, code);
        return UUID.nameUUIDFromBytes((base + "/prepared").getBytes(StandardCharsets.UTF_8)).toString();
    }
    private static final class OwnerFailure extends RuntimeException { private static final long serialVersionUID = 1L; }
    private static <T> T required(T value) { if (value == null) throw new StaleDelivery(); return value; }
    private static String safeCode(String code) { return code != null && code.matches("[A-Z][A-Z0-9_]{0,63}") ? code : "TENANT_INGRESS_OWNER_UNAVAILABLE"; }
    private static DdcTenantIngressException conflict() { return new DdcTenantIngressException(409, "TENANT_INGRESS_IDENTITY_RECEIPT_CONFLICT"); }
    private record CurrentVO(DdcTenantIngressDesiredBO desired, DdcTenantIngressIntentBO intent,
                             DdcTenantIngressDocumentBO document, TenantBO tenant, boolean failedCode) { }
    private record CatalogGateResultBO(boolean mayAuthorize, String policyProfileDigest) { }
    private static final class StaleDelivery extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
