package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigItemBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.*;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigItemRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcPublishTaskRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.PublicationSnapshotBO;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressSnapshotRepository;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressGateEvidenceValidator.GateTargetBO;
import top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressFormats;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotVO;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/** Owns route-publication observations on the Tianshu control PRIMARY. */
@Slf4j
@Service("ddcTenantIngressRoutePublicationService")
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressRoutePublicationService {
    public static final String ROUTE_GATE = "ROUTE_GATE";
    private static final String PUBLISHING = "PUBLISHING";
    private static final String SUCCESS = "SUCCESS";
    private static final String FAILED = "FAILED";
    private static final String PREPARED = "PREPARED";
    private static final String SERVING = "SERVING";
    private static final String REVOKED = "REVOKED";
    private static final Duration DRAIN = Duration.ofSeconds(18);

    @Qualifier("ddcTenantIngressManagementRepository") private final DdcTenantIngressManagementRepository management;
    @Qualifier("ddcTenantIngressSnapshotRepository") private final DdcTenantIngressSnapshotRepository primary;
    @Qualifier("ddcConfigItemRepository") private final DdcConfigItemRepository items;
    @Qualifier("ddcPublishTaskRepository") private final DdcPublishTaskRepository tasks;
    @Qualifier("ddcTenantRegistry") private final DdcTenantRegistry registry;
    @Qualifier("ddcTenantContextExecutor") private final DdcTenantContextExecutor contexts;
    @Qualifier("ddcTenantIngressAcceptedMaterialReader") private final DdcTenantIngressAcceptedMaterialReader accepted;
    @Qualifier("ddcTenantIngressGateEvidenceValidator") private final DdcTenantIngressGateEvidenceValidator evidence;
    @Qualifier("ddcTenantIngressRouteReadTransaction") private final TransactionTemplate reads;
    @Qualifier("ddcTenantIngressRouteWriteTransaction") private final TransactionTemplate writes;
    @Qualifier("tenantIngressMaterialCodec") private final TenantIngressMaterialCodec codec;
    @Qualifier("jacksonObjectMapper") private final ObjectMapper mapper;
    private final DdcTenantIngressProperties properties;

    public ResolveResult resolve(String publisher) {
        return withinAuthority(publisher, reads, () -> {
            Instant issuedAt = primary.primaryObservedAt();
            var head = head(false);
            if (head == null) return new ResolveResult(issuedAt, properties.environment(), null, null, null, null, null, List.of());
            var targets = head.targets().stream().map(target -> new CurrentTargetResult(target.intent().code(), target.intent().host(),
                    target.intent().authHost(), target.document().enabled(), Long.toString(target.intent().fence()),
                    target.document().applications(), snapshotResult(target), target.prior().stream().map(this::priorResult).toList())).toList();
            var desired = head.desired();
            return new ResolveResult(issuedAt, properties.environment(), desired.changeId(), Long.toString(desired.revision()),
                    desired.attempt(), desired.state(), desired.digest(), targets);
        });
    }

    public ReportResult report(String publisher, ReportCommand command) {
        try {
            TenantIngressFormats.positiveLong(command.revision());
            if (command.history() != null) TenantIngressFormats.positiveLong(command.history().revision());
        } catch (IllegalArgumentException malformed) {
            throw new DdcTenantIngressException(400, "TENANT_INGRESS_ROUTE_REPORT_MALFORMED");
        }
        // For an unknown transaction outcome, the publisher repeats the same reportId/content.
        // The next PRIMARY transaction compares the immutable receipts before any new write.
        return withinAuthority(publisher, writes, () -> {
            primary.primaryObservedAt();
            var head = head(true);
            if (head == null || !command.changeId().equals(head.desired().changeId())
                    || !command.revision().equals(Long.toString(head.desired().revision()))
                    || command.attempt() != head.desired().attempt()) throw stale();
            Instant now = primary.primaryObservedAt();
            return switch (command.action()) {
                case FINALIZE, OBSERVE -> terminal(publisher, command, head, now);
                case STOP_RENEWAL, RETIRE -> history(command, head, now);
            };
        });
    }

    private ReportResult terminal(String publisher, ReportCommand command, PublicationHeadBO head, Instant now) {
        if (command.history() != null || command.targets().size() != head.targets().size()) throw stale();
        var byCode = new HashMap<String, TargetReportDTO>();
        for (var target : command.targets()) {
            if (byCode.putIfAbsent(target.code(), target) != null) throw stale();
        }
        String stepName = command.action() == ActionEnum.FINALIZE ? finalStep(command.attempt())
                : "ROUTE_OBSERVE_" + command.attempt() + "_" + command.reportId();
        String requestDigest = codec.digest(mapper.valueToTree(command));
        var rows = management.steps(head.desired().changeId());
        var replay = rows.stream().filter(step -> stepName.equals(step.step())).toList();
        if (!replay.isEmpty()) {
            if (replay.size() != head.targets().size()) throw unavailable();
            String recordedState = receipt(replay.getFirst()).path("state").textValue();
            if (!SUCCESS.equals(recordedState) && !FAILED.equals(recordedState)) throw unavailable();
            for (var row : replay) {
                var receipt = receipt(row);
                if (!requestDigest.equals(row.requestDigest()) || !publisher.equals(receipt.path("publisher").textValue())
                        || !command.reportId().equals(receipt.path("reportId").textValue())) throw stale();
                if (!recordedState.equals(receipt.path("state").textValue())) throw unavailable();
            }
            return result(command, recordedState, null);
        }
        boolean reusedReportId = rows.stream()
                .filter(row -> finalStep(command.attempt()).equals(row.step())
                        || row.step().startsWith("ROUTE_OBSERVE_" + command.attempt() + "_"))
                .anyMatch(row -> command.reportId().equals(receipt(row).path("reportId").textValue()));
        if (reusedReportId) throw stale();
        evidence.requireFresh(command.observedAt(), now);
        boolean observing = command.action() == ActionEnum.OBSERVE;
        if (observing) {
            if (!SUCCESS.equals(head.desired().state()) || !newerThanSuccess(rows, command)) throw stale();
        } else if (!PUBLISHING.equals(head.desired().state())) {
            throw stale();
        }
        var locked = new ArrayList<GateInputBO>();
        for (var target : head.targets()) {
            var proof = byCode.get(target.intent().code());
            if (proof == null) throw stale();
            boolean enabled = target.document().enabled();
            requireOwnerStep(rows, target);
            var current = enabled ? management.lockPublicationSnapshot(target.intent(), head.desired().revision()).orElseThrow(
                    DdcTenantIngressRoutePublicationService::stale) : null;
            var digest = current == null ? null : current.digest();
            var material = current == null ? null : checkedMaterial(target, current).snapshot();
            var input = new GateTargetBO(target.intent().code(), target.intent().host(), target.intent().authHost(),
                    enabled, command.revision(), Long.toString(target.intent().fence()), digest,
                    Set.copyOf(target.document().applications()), material);
            evidence.requireFinalTarget(proof, input, command.observedAt(), now);
            if (!observing && proof.outcome() == OutcomeEnum.PASSED) requirePriorDrains(target, now);
            locked.add(new GateInputBO(target, proof, current));
        }
        int passed = (int) locked.stream().filter(row -> row.proof().outcome() == OutcomeEnum.PASSED).count();
        String next = passed == locked.size() ? SUCCESS : FAILED;
        if (observing && !FAILED.equals(next)) throw stale();
        if (observing) management.changeDesiredState(head.desired(), FAILED, command.attempt());
        for (var input : locked) {
            var row = management.beginStep(command.changeId(), input.target().intent().code(), stepName, requestDigest);
            var receipt = mapper.createObjectNode().put("publisher", publisher).put("reportId", command.reportId())
                    .put("observedAt", command.observedAt().toString()).put("state", next);
            receipt.set("evidence", mapper.valueToTree(input.proof()));
            management.completeStep(row, canonical(receipt));
            if (SUCCESS.equals(next) && input.snapshot() != null) management.promotePublicationSnapshot(input.snapshot());
        }
        if (!observing) management.changeDesiredState(head.desired(), next, command.attempt());
        var taskEvidence = mapper.createObjectNode().put("schemaVersion", 1).put("kind", "TENANT_INGRESS")
                .put("phase", ROUTE_GATE).put("reportId", command.reportId()).put("observedAt", command.observedAt().toString())
                .put("receiptStep", stepName);
        taskEvidence.putArray("targets");
        if (!management.finishRouteTask(head.task(), next, taskEvidence, passed, locked.size() - passed,
                LocalDateTime.ofInstant(now, ZoneOffset.UTC))) throw stale();
        return result(command, next, null);
    }

    private ReportResult history(ReportCommand command, PublicationHeadBO head, Instant now) {
        evidence.requireFresh(command.observedAt(), now);
        var claimed = command.history();
        if (claimed == null || command.targets().size() != 1) throw stale();
        var proof = command.targets().getFirst();
        var target = head.targets().stream().filter(value -> claimed.code().equals(value.intent().code())).findFirst().orElseThrow(
                DdcTenantIngressRoutePublicationService::stale);
        var intent = target.intent();
        var digest = target.current() == null ? null : target.current().digest();
        evidence.requireTargetTuple(proof, intent.code(), intent.host(), Long.toString(intent.fence()), digest);
        evidence.requireRouteInventory(proof, intent.code());
        long revision = TenantIngressFormats.positiveLong(claimed.revision());
        if (!intent.host().equals(claimed.host()) || revision >= head.desired().revision()) throw stale();
        var snapshot = management.lockPublicationSnapshot(intent, revision).orElseThrow(DdcTenantIngressRoutePublicationService::stale);
        if (!claimed.digest().equals(snapshot.digest()) || !claimed.fence().equals(Long.toString(snapshot.fence()))) throw stale();
        if (snapshot.retiredAt() != null) return result(command, "RETIRED", drainNotBefore(snapshot));
        if (command.action() == ActionEnum.RETIRE) {
            evidence.requireNoReference(proof, intent.code(), claimed.revision());
            if (!REVOKED.equals(snapshot.state()) || !drained(snapshot, now)) throw notDrained();
            management.retirePublicationSnapshot(snapshot);
            return result(command, "RETIRED", drainNotBefore(snapshot));
        }
        if (!snapshot.logicallyRevoked()) {
            if (!SUCCESS.equals(head.desired().state())) throw stale();
            evidence.requireNoReference(proof, intent.code(), claimed.revision());
        }
        if (!REVOKED.equals(snapshot.state())) {
            management.stopSnapshotRenewal(snapshot);
            return result(command, REVOKED, null);
        }
        if (snapshot.drainObservedAt() == null) {
            management.observeSnapshotDrain(snapshot);
            snapshot = management.lockPublicationSnapshot(intent, revision).orElseThrow(DdcTenantIngressRoutePublicationService::stale);
            if (snapshot.drainObservedAt() == null) throw unavailable();
        }
        return result(command, "DRAINING", drainNotBefore(snapshot));
    }

    private PublicationHeadBO head(boolean lock) {
        String environment = properties.environment();
        String biz = DdcTenantIngressAccessPolicy.BIZ_CODE;
        String app = DdcTenantIngressAccessPolicy.APP_CODE;
        String resource = DdcTenantIngressAccessPolicy.RESOURCE_NAME;
        var item = (lock ? items.findForPublishByBizCodeAndEnvAndAppCodeAndResourceName(biz, environment, app, resource)
                         : items.findByBizCodeAndEnvAndAppCodeAndResourceName(biz, environment, app, resource)).orElse(null);
        if (item == null || item.getPublishedVersion() == null) return null;
        var desired = management.desired(item.getId(), item.getPublishedVersion()).orElseThrow(DdcTenantIngressRoutePublicationService::unavailable);
        var task = (lock ? tasks.findForUpdateByChangeId(desired.changeId()) : tasks.findByChangeId(desired.changeId())).orElseThrow(
                DdcTenantIngressRoutePublicationService::unavailable);
        requireCurrent(item, desired, task);
        var document = accepted.read(desired);
        if (!environment.equals(document.environment())) throw unavailable();
        var intents = lock ? management.lockIntents(environment) : management.intents(environment);
        var byCode = new HashMap<String, DdcTenantIngressIntentBO>();
        for (var intent : intents) {
            if (byCode.putIfAbsent(intent.code(), intent) != null) throw unavailable();
        }
        var snapshots = new HashMap<String, List<PublicationSnapshotBO>>();
        for (var row : management.publicationSnapshots(environment, desired.revision())) {
            snapshots.computeIfAbsent(row.host(), host -> new ArrayList<>()).add(row);
        }
        var targets = new ArrayList<TargetBO>();
        for (var tenant : document.tenants()) {
            var intent = byCode.remove(tenant.code());
            if (intent == null || !intent.host().equals(tenant.hostname()) || !intent.authHost().equals("auth-" + tenant.hostname())
                    || intent.revoked() == tenant.enabled()) throw unavailable();
            var all = snapshots.remove(intent.host());
            var prior = new ArrayList<PublicationSnapshotBO>();
            PublicationSnapshotBO current = null;
            if (all != null) for (var row : all) {
                if (!Objects.equals(intent.identityTenantId(), row.identityTenantId()) || intent.fence() != row.currentFence()
                        || intent.revoked() != row.bindingRevoked()) throw unavailable();
                if (row.revision() == desired.revision()) {
                    if (current != null || !tenant.enabled()) throw unavailable();
                    current = row;
                } else if (row.revision() < desired.revision()) {
                    prior.add(row);
                }
            }
            targets.add(new TargetBO(tenant, intent, current, List.copyOf(prior)));
        }
        if (!byCode.isEmpty() || !snapshots.isEmpty()) throw unavailable();
        return new PublicationHeadBO(desired, task, List.copyOf(targets));
    }

    private static void requireCurrent(DdcConfigItemBO item, DdcTenantIngressDesiredBO desired, DdcPublishTaskBO task) {
        if (!DdcTenantIngressAccessPolicy.isReservedDocument(item) || !DdcTenantIngressAccessPolicy.NAMESPACE_CODE.equals(item.getNamespace())
                || !DdcTenantIngressAccessPolicy.FORMAT.equals(item.getFormat()) || !DdcTenantIngressProvisioningService.isIngress(task)
                || !Objects.equals(item.getTenantId(), task.getTenantId()) || !Objects.equals(item.getId(), task.getConfigItemId())
                || !Objects.equals(item.getPublicId(), task.getConfigId()) || !Objects.equals(item.getPublishedVersion(), task.getTargetVersion())
                || !Objects.equals(task.getAttemptCount(), desired.attempt()) || !Objects.equals(task.getStatus(), desired.state())
                || !Objects.equals(task.getChangeId(), desired.changeId()) || !Set.of(PUBLISHING, FAILED, SUCCESS).contains(desired.state())) {
            throw unavailable();
        }
    }

    private static void requireOwnerStep(List<DdcTenantIngressStepBO> rows, TargetBO target) {
        String step = target.document().enabled() ? "READY" : "DISABLED_LOCAL";
        if (rows.stream().noneMatch(row -> target.intent().code().equals(row.code()) && step.equals(row.step())
                && "SUCCEEDED".equals(row.state()))) throw stale();
    }

    private static void requirePriorDrains(TargetBO target, Instant primaryTime) {
        for (var prior : target.prior()) {
            if (prior.logicallyRevoked() && !drained(prior, primaryTime)) throw notDrained();
        }
    }

    private static boolean newerThanSuccess(List<DdcTenantIngressStepBO> rows, ReportCommand command) {
        String gate = finalStep(command.attempt());
        return rows.stream().filter(row -> gate.equals(row.step())).map(DdcTenantIngressRoutePublicationService::receipt)
                .map(value -> Instant.parse(value.path("observedAt").textValue()))
                .max(Instant::compareTo).filter(command.observedAt()::isAfter).isPresent();
    }

    private SnapshotResult snapshotResult(TargetBO target) {
        if (target.current() == null) return null;
        var current = target.current();
        return new SnapshotResult(Long.toString(current.revision()), current.digest(), current.state(),
                checkedMaterial(target, current).json());
    }

    private PriorRevisionResult priorResult(PublicationSnapshotBO row) {
        return new PriorRevisionResult(Long.toString(row.revision()), Long.toString(row.fence()), row.digest(),
                row.logicallyRevoked() ? REVOKED : row.state(), row.drainObservedAt(), drainNotBefore(row));
    }

    private MaterialBO checkedMaterial(TargetBO target, PublicationSnapshotBO row) {
        if (row.logicallyRevoked() || !Set.of(PREPARED, SERVING).contains(row.state()) || row.material() == null) throw unavailable();
        try {
            var material = DdcConfigCanonicalJson.parse(row.material().getBytes(StandardCharsets.UTF_8));
            var snapshot = codec.decode(material);
            if (!row.digest().equals(codec.digest(material)) || !row.material().equals(canonical(material))
                    || !target.intent().host().equals(snapshot.host()) || !target.intent().authHost().equals(snapshot.authHost())
                    || !Long.toString(row.identityTenantId()).equals(snapshot.identityTenantId())
                    || !Long.toString(row.revision()).equals(snapshot.revision())
                    || !Set.copyOf(target.document().applications()).equals(snapshot.configs().keySet())) throw unavailable();
            return new MaterialBO(material, snapshot);
        } catch (IllegalArgumentException malformed) {
            throw unavailable();
        }
    }

    private String canonical(JsonNode node) { return new String(codec.canonicalBytes(node), StandardCharsets.UTF_8); }

    static String finalStep(int attempt) { return "ROUTE_GATE_" + attempt; }

    static JsonNode receipt(DdcTenantIngressStepBO row) {
        if (!"SUCCEEDED".equals(row.state()) || row.result() == null) throw unavailable();
        return DdcConfigCanonicalJson.parse(row.result().getBytes(StandardCharsets.UTF_8));
    }

    private static boolean drained(PublicationSnapshotBO snapshot, Instant time) {
        Instant notBefore = drainNotBefore(snapshot);
        return notBefore != null && !time.isBefore(notBefore);
    }

    private static Instant drainNotBefore(PublicationSnapshotBO snapshot) {
        return snapshot.drainObservedAt() == null ? null : snapshot.drainObservedAt().plus(DRAIN);
    }

    private <T> T withinAuthority(String publisher, TransactionTemplate transaction, Supplier<T> action) {
        try {
            var owner = registry.requireByIdentityTenantId(properties.controlOwnerIdentityTenantId().toString());
            var context = new DdcTenantContextDTO(owner.getTenantId(), owner.getIdentityTenantId(), "service:tenant-ingress:" + publisher);
            return contexts.call(context, () -> Objects.requireNonNull(transaction.execute(status -> action.get())));
        } catch (DdcTenantIngressException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            if (DdcTenantIngressManagementRepository.STALE_WRITE.equals(failure.getMessage())) throw stale();
            log.debug("Tenant ingress route authority failed: {}", failure.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private static ReportResult result(ReportCommand command, String state, Instant drainNotBefore) {
        return new ReportResult(command.reportId(), state, drainNotBefore);
    }

    private static DdcTenantIngressException stale() { return new DdcTenantIngressException(409, "TENANT_INGRESS_ROUTE_REPORT_STALE"); }
    private static DdcTenantIngressException notDrained() { return new DdcTenantIngressException(409, "TENANT_INGRESS_ROUTE_DRAIN_INCOMPLETE"); }
    private static DdcTenantIngressException unavailable() { return new DdcTenantIngressException(503, "TENANT_INGRESS_ROUTE_AUTHORITY_UNAVAILABLE"); }

    private record PublicationHeadBO(DdcTenantIngressDesiredBO desired, DdcPublishTaskBO task, List<TargetBO> targets) { }
    private record TargetBO(TenantBO document, DdcTenantIngressIntentBO intent, PublicationSnapshotBO current, List<PublicationSnapshotBO> prior) { }
    private record GateInputBO(TargetBO target, TargetReportDTO proof, PublicationSnapshotBO snapshot) { }
    private record MaterialBO(JsonNode json, TenantIngressSnapshotVO snapshot) { }
}
