package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.mybatis.operationlog.OperationLogEvent;
import top.egon.cola.component.common.mybatis.operationlog.OperationLogOutcomeEnum;
import top.egon.cola.component.common.mybatis.operationlog.OperationLogPhaseEnum;
import top.egon.cola.component.common.mybatis.operationlog.OperationLogRecorder;
import top.egon.cola.component.outbox.api.OutboxMessage;
import top.egon.cola.component.outbox.api.TransactionalOutbox;
import top.egon.cola.component.outbox.common.exception.OutboxException;
import top.egon.cola.component.tianshu.admin.common.DdcAdminException;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcAdminProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigItemBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigVersionBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigPreviewQuery;
import top.egon.cola.component.tianshu.admin.model.dto.DdcPublishRequest;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigPreviewVO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigPreviewVO.ConfigChangeEnum;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigPreviewVO.ConfigChangeVO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcPublishResultVO;
import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigItemRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigVersionRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcPublishTaskRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.AcceptDesiredCommand;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository.ReserveIntentCommand;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.service.publish.PublishFailureRecorder;
import top.egon.cola.component.tianshu.format.DdcChecksum;
import top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson;
import top.egon.cola.component.tianshu.model.config.DdcConfigBaselineVO.ReloadModeEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.APP_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.BIZ_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.ENV;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.FORMAT;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.NAMESPACE_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.RESOURCE_NAME;

/** Accepts one immutable desired tenant ingress revision. External owner writes are handled by Outbox delivery. */
@Slf4j
@Service("ddcTenantIngressPublicationService")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressPublicationService {
    private static final String EXPLICIT_DISABLE_REQUIRED = "TENANT_INGRESS_EXPLICIT_DISABLE_REQUIRED";
    private static final String INVALID_REQUEST = "TENANT_INGRESS_PUBLICATION_REQUEST_INVALID";
    private static final String UNAVAILABLE = "TENANT_INGRESS_PUBLICATION_UNAVAILABLE";
    private static final String REPLAY_CONFLICT = "TENANT_INGRESS_CHANGE_ID_CONFLICT";
    private static final String RETRY_CONFLICT = "TENANT_INGRESS_RETRY_NOT_CURRENT_FAILED";
    private static final String DRAFT_KIND = "TENANT_INGRESS_DRAFT";
    private static final String DESIRED_KIND = "TENANT_INGRESS_DESIRED";
    private static final String TASK_KIND = "TENANT_INGRESS";
    private static final String PUBLISHING = "PUBLISHING";
    private static final String FAILED = "FAILED";
    private static final String SUPERSEDED = "SUPERSEDED";
    private static final String OWNERSHIP_CONFLICT = DdcTenantIngressManagementRepository.OWNERSHIP_CONFLICT;
    private static final String STALE_WRITE = DdcTenantIngressManagementRepository.STALE_WRITE;
    private static final Method PUBLISH_METHOD = sourceMethod("publish", DdcPublishRequest.class, String.class);
    private static final Method RETRY_METHOD = sourceMethod("retry", String.class, String.class);

    private final DdcTenantIngressAccessPolicy access;
    @Qualifier("ddcConfigItemRepository") private final DdcConfigItemRepository items;
    @Qualifier("ddcConfigVersionRepository") private final DdcConfigVersionRepository versions;
    @Qualifier("ddcPublishTaskRepository") private final DdcPublishTaskRepository tasks;
    @Qualifier("ddcTenantIngressManagementRepository") private final DdcTenantIngressManagementRepository management;
    @Qualifier("ddcTenantIngressDocumentValidator") private final DdcTenantIngressDocumentValidator documents;
    @Qualifier("ddcTenantIngressAcceptedMaterialReader") private final DdcTenantIngressAcceptedMaterialReader acceptedMaterials;
    @Qualifier("ddcTenantIngressInputMaterialCodec") private final TenantIngressMaterialCodec codec;
    @Qualifier("ddcTenantIngressProvisionCommandFactory") private final DdcTenantIngressProvisionCommandFactory commands;
    private final ObjectProvider<DdcTenantIngressProvisioningClient> provisioning;
    @Qualifier("transactionalOutbox") private final TransactionalOutbox outbox;
    @Qualifier("operationLogRecorder") private final OperationLogRecorder operationLog;
    @Qualifier("publishFailureRecorder") private final PublishFailureRecorder recovery;
    @Qualifier("egon.cola.component.tianshu.admin-top.egon.cola.component.tianshu.admin.config.DdcAdminProperties")
    private final DdcAdminProperties properties;
    @Qualifier("ddcPublishTransactionTemplate") private final TransactionTemplate transaction;
    @Qualifier("ddcPublishClock") private final Clock clock;
    private final DdcTenantIngressProvisioningProperties provisioningProperties;

    public DdcTenantIngressDocumentBO validateDraft(DdcConfigItemBO item, String content) {
        long owner = access.requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_WRITE).tenantId();
        if (item != null) requireDocument(item, owner);
        var document = documents.parse(content);
        verifyHistory(document, previous(item), management.intents(ENV));
        return document;
    }

    public JsonNode freezeDraft(DdcConfigItemBO item, String content) {
        return versionManifest(envelope(DRAFT_KIND, validateDraft(item, content)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public DdcConfigPreviewVO preview(DdcConfigPreviewQuery query) {
        long owner = access.requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_READ).tenantId();
        access.requireWriteDraft(query.getBizCode(), NAMESPACE_CODE, query.getEnv(), query.getAppCode(), RESOURCE_NAME, FORMAT);
        if (!DdcTenantIngressAccessPolicy.isReservedDocument(query.getBizCode(), query.getEnv(), query.getAppCode(), RESOURCE_NAME)) {
            throw new DdcTenantIngressAccessPolicy.Forbidden();
        }
        boolean hasId = query.getConfigId() != null;
        if (hasId != (query.getExpectedVersion() != null)) {
            throw new DdcTenantIngressException(400, "TIANSHU_CONFIG_PREVIEW_ID_VERSION_REQUIRED");
        }
        var item = findDocument(false).orElse(null);
        if (!hasId && item != null) throw conflict("TIANSHU_CONFIG_PREVIEW_SCOPE_ALREADY_EXISTS");
        if (hasId && (item == null || !Objects.equals(item.getPublicId(), query.getConfigId())
                || !Objects.equals(item.getCurrentVersion(), query.getExpectedVersion()))) {
            throw conflict("TIANSHU_CONFIG_PREVIEW_REVISION_MISMATCH");
        }
        if (item != null) requireDocument(item, owner);
        var before = previous(item);
        var candidate = documents.parse(query.getContent());
        var priorTenants = verifyHistory(candidate, before, management.intents(ENV));
        var changes = new ArrayList<ConfigChangeVO>();
        for (TenantBO tenant : candidate.tenants()) {
            TenantBO previous = priorTenants.get(tenant.code());
            if (!tenant.equals(previous)) {
                changes.add(new ConfigChangeVO(tenant.code(), ReloadModeEnum.RESTART,
                        previous == null ? ConfigChangeEnum.ADDED : ConfigChangeEnum.UPDATED));
            }
        }
        return new DdcConfigPreviewVO(before == null ? null : Long.toString(before.revision()),
                !changes.isEmpty(), changes, List.of(), List.of());
    }

    public DdcPublishResultVO publish(DdcPublishRequest request, String operator) {
        long started = System.nanoTime();
        var owner = access.requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_PUBLISH);
        requireNoTransaction();
        var command = acceptedCommand(request);
        Selection preflight = inspect(() -> {
            var config = requireDocument(findDocument(true).orElseThrow(() -> conflict(STALE_WRITE)), owner.tenantId());
            var replay = tasks.findByChangeId(command.changeId()).orElse(null);
            if (replay != null) {
                verifyReplay(owner.tenantId(), config, command, replay);
                return new Selection(null, List.of(), replay);
            }
            requireExpectedVersion(config, command);
            var intents = management.intents(ENV);
            verifyHistory(command.document(), previous(config), intents);
            return new Selection(draftHead(config), intents, null);
        });
        if (preflight.replay() != null) return DdcPublishResultVO.from(preflight.replay());

        verifyOwnerInputs(command, preflight.intents());
        var task = commit(command.changeId(), () -> accept(owner, command, preflight.head(), started), recovered ->
                inspect(() -> {
                    var config = requireDocument(findDocument(true).orElseThrow(() -> conflict(STALE_WRITE)), owner.tenantId());
                    verifyReplay(owner.tenantId(), config, command, recovered);
                    return recovered;
                }));
        return DdcPublishResultVO.from(task);
    }

    public DdcPublishResultVO retry(String changeId, String operator) {
        long started = System.nanoTime();
        var owner = access.requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_PUBLISH);
        requireNoTransaction();
        requireChangeId(changeId);
        var task = inspect(() -> tasks.findByChangeId(changeId).orElseThrow(() -> conflict(RETRY_CONFLICT)));
        if (!isTenantIngress(task) || !Objects.equals(owner.tenantId(), task.getTenantId()) || task.getAttemptCount() == null) {
            throw conflict(RETRY_CONFLICT);
        }
        if (!provisioningProperties.catalogGatedBindings().isEmpty() && List.of(PUBLISHING, "SUCCESS").contains(task.getStatus())) {
            var continued = commit(changeId, () -> continueCatalog(owner.tenantId(), task, started),
                    recovered -> inspect(() -> verifyRecoveredCatalogContinuation(owner.tenantId(), task, recovered)));
            // The retry response acknowledges the release command. The task query reports later Route progress.
            var receipt = DdcPublishResultVO.from(continued);
            receipt.setStatus(PUBLISHING);
            receipt.setAckCount(0);
            receipt.setFailedCount(0);
            receipt.setIgnoredCount(0);
            receipt.setTimeoutCount(0);
            receipt.setErrorMessage(null);
            return receipt;
        }
        if (!FAILED.equals(task.getStatus())) throw conflict(RETRY_CONFLICT);
        int nextAttempt = Math.addExact(task.getAttemptCount(), 1);
        var retried = commit(changeId, () -> retry(owner.tenantId(), task, nextAttempt, started),
                recovered -> inspect(() -> verifyRecoveredRetry(owner.tenantId(), task, nextAttempt, recovered)));
        return DdcPublishResultVO.from(retried);
    }

    public DdcTenantIngressDocumentBO readAccepted(DdcTenantIngressDesiredBO desired) {
        return acceptedMaterials.read(desired);
    }

    public static boolean isTenantIngress(DdcPublishTaskBO task) {
        if (task == null || !DdcTenantIngressAccessPolicy.isReservedDocument(task)
                || !NAMESPACE_CODE.equals(task.getNamespace()) || task.getPlatformEvidence() == null) {
            return false;
        }
        JsonNode evidence = task.getPlatformEvidence();
        return evidence.isObject() && evidence.path("schemaVersion").isInt()
                && evidence.path("schemaVersion").intValue() == 1 && TASK_KIND.equals(evidence.path("kind").textValue())
                && evidence.path("targets").isArray();
    }

    private DdcPublishTaskBO accept(DdcTenantContextDTO owner, AcceptedCommand command, DraftHead observed, long started) {
        var config = requireDocument(findDocument(true).orElseThrow(() -> conflict(STALE_WRITE)), owner.tenantId());
        var replay = tasks.findByChangeId(command.changeId()).orElse(null);
        if (replay != null) {
            verifyReplay(owner.tenantId(), config, command, replay);
            return replay;
        }
        requireExpectedVersion(config, command);
        if (!observed.equals(draftHead(config))) throw conflict(STALE_WRITE);

        var previous = previous(config);
        var lockedIntents = management.lockIntents(ENV);
        var previousTenants = verifyHistory(command.document(), previous, lockedIntents);
        long enabledCount = command.document().tenants().stream().filter(TenantBO::enabled).count();
        if (management.retainedSnapshotCount(ENV) + enabledCount > DdcTenantIngressManagementRepository.MAX_RETAINED_SNAPSHOTS) {
            throw conflict(DdcTenantIngressManagementRepository.SNAPSHOT_CAPACITY);
        }
        applyIntents(command, byIntentCode(lockedIntents), previousTenants);

        Instant occurredAt = clock.instant();
        LocalDateTime now = LocalDateTime.ofInstant(occurredAt, ZoneOffset.UTC);
        supersede(owner.tenantId(), config, previous, now);
        String previousBody = config.getContent();
        Long previousRevision = config.getPublishedVersion();
        config.setContent(command.body()).setCurrentVersion(command.revision()).setUpdatedAt(now);
        try {
            items.update(config);
        } catch (DdcAdminException staleConfig) {
            throw conflict(STALE_WRITE);
        }
        versions.insert(DdcConfigVersionBO.builder().tenantId(owner.tenantId()).configItemId(config.getId())
                .configId(config.getPublicId()).bizCode(BIZ_CODE).appCode(APP_CODE).env(ENV).namespace(NAMESPACE_CODE)
                .resourceName(RESOURCE_NAME).configRevision(command.revision()).oldContent(previousBody)
                .newContent(command.body()).manifestJson(versionManifest(command.envelope())).format(FORMAT)
                .changeType("UPDATE").changeReason("publish tenant ingress").operator(owner.actor())
                .createdAt(now).build());
        String material = new String(codec.canonicalBytes(command.envelope()), StandardCharsets.UTF_8);
        management.acceptDesired(new AcceptDesiredCommand(config.getId(), command.revision(), command.changeId(),
                material, command.digest()));
        var taskInput = DdcPublishTaskBO.builder().tenantId(owner.tenantId()).changeId(command.changeId())
                .configItemId(config.getId()).configId(config.getPublicId()).bizCode(BIZ_CODE).appCode(APP_CODE).env(ENV)
                .namespace(NAMESPACE_CODE).resourceName(RESOURCE_NAME).targetVersion(command.revision())
                .publishMode("ASYNC").platformEvidence(evidence("PROVISIONING"))
                .resourceChecksum(command.checksum()).attemptCount(1).status(PUBLISHING)
                .targetCount(command.document().tenants().size()).ackCount(0).failedCount(0).ignoredCount(0)
                .timeoutCount(0).timeoutMs(command.timeout()).operator(owner.actor()).createdAt(now).updatedAt(now).build();
        DdcPublishTaskBO accepted;
        try {
            accepted = tasks.insert(taskInput);
        } catch (DdcAdminException conflictingChange) {
            if ("publish change id already exists".equals(conflictingChange.getMessage())) throw conflict(REPLAY_CONFLICT);
            throw conflictingChange;
        }
        if (items.advancePublishedVersion(config.getPublicId(), previousRevision, command.revision(), now) != 1) {
            throw conflict(STALE_WRITE);
        }
        recordAccepted(accepted, PUBLISH_METHOD, started);
        enqueue(owner.tenantId(), accepted, command.document(), occurredAt);
        return accepted;
    }

    private void verifyOwnerInputs(AcceptedCommand command, List<DdcTenantIngressIntentBO> priorIntents) {
        requireNoTransaction();
        var intents = byIntentCode(priorIntents);
        for (TenantBO entry : command.document().tenants()) {
            var prior = intents.get(entry.code());
            if (!entry.enabled() && prior != null) continue;
            if (DdcTenantIngressCatalogGate.applies(provisioningProperties, entry.code(), entry.provisioning().mode())
                    && (!DdcTenantIngressCatalogGate.open(provisioningProperties, clock.instant())
                            || !DdcTenantIngressCatalogGate.FULL_APPLICATIONS.equals(entry.applications().stream().sorted().toList()))) {
                throw DdcTenantIngressCatalogGate.conflict();
            }
            var provisioningClient = provisioning.getIfAvailable();
            if (provisioningClient == null) throw unavailable(UNAVAILABLE);
            var current = prior != null && prior.identityTenantId() == null
                    ? commands.origin(prior)
                    : commands.current(command.document(), entry, command.changeId(), command.revision(),
                            prior == null ? null : prior.originChangeId());
            provisioningClient.validateIdentity(current);
        }
    }

    private void applyIntents(AcceptedCommand command, Map<String, DdcTenantIngressIntentBO> lockedIntents,
            Map<String, TenantBO> previousTenants) {
        for (TenantBO entry : command.document().tenants()) {
            var intent = lockedIntents.get(entry.code());
            if (intent == null) {
                var origin = commands.current(command.document(), entry, command.changeId(), command.revision(), null);
                intent = management.reserveIntent(new ReserveIntentCommand(ENV, entry.code(), origin.host(), origin.authHost(),
                        origin.mode(), adoptedId(entry), origin.initialAdminSubject(), command.changeId(), command.revision(),
                        commands.digest(origin), commands.canonical(origin)));
            }
            var previous = previousTenants.get(entry.code());
            boolean appRemoved = previous != null && !entry.applications().containsAll(previous.applications());
            if (!entry.enabled() || intent.revoked() || appRemoved) {
                management.advanceIntentFence(intent, !entry.enabled());
            }
        }
    }

    private void supersede(long owner, DdcConfigItemBO config, DdcTenantIngressDesiredBO previous, LocalDateTime now) {
        if (previous == null || !List.of(PUBLISHING, FAILED).contains(previous.state())) return;
        var task = tasks.findForUpdateByChangeId(previous.changeId()).orElseThrow(() -> unavailable(UNAVAILABLE));
        requireCurrent(owner, config, task, previous, STALE_WRITE);
        var priorEvidence = ((ObjectNode) task.getPlatformEvidence()).deepCopy().put("phase", SUPERSEDED);
        if (!management.updateTask(task, SUPERSEDED, priorEvidence, null, now)) throw conflict(STALE_WRITE);
        management.changeDesiredState(previous, SUPERSEDED, previous.attempt());
    }

    private DdcPublishTaskBO retry(long owner, DdcPublishTaskBO observed, int attempt, long started) {
        var config = requireDocument(findDocument(true).orElseThrow(() -> conflict(RETRY_CONFLICT)), owner);
        var task = tasks.findForUpdateByChangeId(observed.getChangeId()).orElseThrow(() -> conflict(RETRY_CONFLICT));
        var desired = previous(config);
        requireCurrent(owner, config, task, desired, RETRY_CONFLICT);
        if (!FAILED.equals(task.getStatus()) || !FAILED.equals(desired.state())
                || !Objects.equals(task.getVersion(), observed.getVersion()) || task.getAttemptCount() != attempt - 1) {
            throw conflict(RETRY_CONFLICT);
        }
        var document = readAccepted(desired);
        Instant occurredAt = clock.instant();
        LocalDateTime now = LocalDateTime.ofInstant(occurredAt, ZoneOffset.UTC);
        if (!management.retryTask(task, now)) throw conflict(RETRY_CONFLICT);
        management.changeDesiredState(desired, PUBLISHING, attempt);
        for (var step : management.steps(task.getChangeId())) {
            if (FAILED.equals(step.state())) {
                management.beginStep(task.getChangeId(), step.code(), step.step(), step.requestDigest());
            }
        }
        task.setPlatformEvidence(evidence("PROVISIONING")).setStatus(PUBLISHING).setAttemptCount(attempt)
                .setFailureStage(null).setErrorMessage(null).setDispatchedAt(null).setCompletedAt(null).setUpdatedAt(now)
                .setAckCount(0).setFailedCount(0).setIgnoredCount(0).setTimeoutCount(0);
        recordAccepted(task, RETRY_METHOD, started);
        enqueue(owner, task, document, occurredAt);
        return task;
    }

    private DdcPublishTaskBO continueCatalog(long owner, DdcPublishTaskBO observed, long started) {
        var config = requireDocument(findDocument(true).orElseThrow(DdcTenantIngressCatalogGate::conflict), owner);
        var task = tasks.findForUpdateByChangeId(observed.getChangeId()).orElseThrow(DdcTenantIngressCatalogGate::conflict);
        var desired = previous(config);
        requireCurrent(owner, config, task, desired, DdcTenantIngressCatalogGate.CONFLICT);
        var steps = catalogContinuationSteps(owner, observed, task, desired);
        if (steps.stream().noneMatch(DdcTenantIngressCatalogGate::pending)) return task;
        if (!PUBLISHING.equals(task.getStatus()) || !DdcTenantIngressCatalogGate.WAITING.equals(task.getPlatformEvidence().path("phase").textValue())
                || !Objects.equals(task.getVersion(), observed.getVersion())) throw DdcTenantIngressCatalogGate.conflict();

        Instant now = clock.instant();
        if (!DdcTenantIngressCatalogGate.open(provisioningProperties, now)) throw DdcTenantIngressCatalogGate.conflict();
        String profile = provisioningProperties.authorizationPolicyProfileDigest();
        for (var step : steps) {
            if (!DdcTenantIngressCatalogGate.pending(step)) continue;
            String eventId = DdcTenantIngressChangedEvent.catalogContinuationId(owner, desired.changeId(), desired.revision(),
                    desired.attempt(), step.code());
            management.completeStep(step, DdcTenantIngressCatalogGate.releaseReceipt(codec, eventId, desired.attempt(), profile));
            enqueue(owner, new DdcTenantIngressChangedEvent(eventId, DdcTenantIngressChangedEvent.SCHEMA_VERSION,
                    ENV, step.code(), Long.toString(desired.revision()), now));
        }
        var nextEvidence = evidence("PROVISIONING");
        if (!management.updateTask(task, PUBLISHING, nextEvidence, null, LocalDateTime.ofInstant(now, ZoneOffset.UTC))) {
            throw DdcTenantIngressCatalogGate.conflict();
        }
        recordAccepted(task, RETRY_METHOD, started);
        return task.setPlatformEvidence(nextEvidence);
    }

    private DdcPublishTaskBO verifyRecoveredCatalogContinuation(long owner, DdcPublishTaskBO observed, DdcPublishTaskBO recovered) {
        var config = requireDocument(findDocument(true).orElseThrow(DdcTenantIngressCatalogGate::conflict), owner);
        var task = tasks.findForUpdateByChangeId(observed.getChangeId()).orElseThrow(DdcTenantIngressCatalogGate::conflict);
        var desired = previous(config);
        requireCurrent(owner, config, task, desired, DdcTenantIngressCatalogGate.CONFLICT);
        var steps = catalogContinuationSteps(owner, observed, task, desired);
        if (!Objects.equals(task.getId(), recovered.getId()) || !task.getChangeId().equals(recovered.getChangeId())
                || !Objects.equals(task.getAttemptCount(), recovered.getAttemptCount())
                || steps.stream().anyMatch(DdcTenantIngressCatalogGate::pending)) {
            throw DdcTenantIngressCatalogGate.conflict();
        }
        return task;
    }

    private List<DdcTenantIngressStepBO> catalogContinuationSteps(long owner, DdcPublishTaskBO observed, DdcPublishTaskBO task,
            DdcTenantIngressDesiredBO desired) {
        String profile = provisioningProperties.authorizationPolicyProfileDigest();
        if (!List.of(PUBLISHING, "SUCCESS").contains(task.getStatus()) || !DdcTenantIngressCatalogGate.open(provisioningProperties, clock.instant())
                || profile == null || !Objects.equals(task.getId(), observed.getId())
                || !Objects.equals(task.getAttemptCount(), observed.getAttemptCount())
                || !Objects.equals(task.getResourceChecksum(), observed.getResourceChecksum())) {
            throw DdcTenantIngressCatalogGate.conflict();
        }
        var document = readAccepted(desired);
        var intents = byIntentCode(management.lockIntents(ENV));
        List<DdcTenantIngressStepBO> steps = new ArrayList<>();
        for (var tenant : document.tenants()) {
            if (!tenant.enabled() || !DdcTenantIngressCatalogGate.applies(provisioningProperties, tenant.code(), tenant.provisioning().mode())) continue;
            var intent = intents.get(tenant.code());
            if (intent == null || intent.identityTenantId() == null || intent.identityTenantId() <= 0 || intent.revoked()) {
                throw DdcTenantIngressCatalogGate.conflict();
            }
            var command = commands.current(document, tenant, desired.changeId(), desired.revision(), intent.originChangeId());
            if (!DdcTenantIngressCatalogGate.FULL_APPLICATIONS.equals(command.applications())) throw DdcTenantIngressCatalogGate.conflict();
            String commandDigest = commands.digest(command);
            var clients = management.step(desired.changeId(), tenant.code(), "CLIENTS").orElseThrow(DdcTenantIngressCatalogGate::conflict);
            var gate = management.step(desired.changeId(), tenant.code(), DdcTenantIngressCatalogGate.STEP)
                    .orElseThrow(DdcTenantIngressCatalogGate::conflict);
            if (!"SUCCEEDED".equals(clients.state()) || !commandDigest.equals(clients.requestDigest())
                    || !DdcTenantIngressCatalogGate.requestDigest(codec, commandDigest, provisioningProperties.catalogGateExpiresAt())
                        .equals(gate.requestDigest())) throw DdcTenantIngressCatalogGate.conflict();
            if (!DdcTenantIngressCatalogGate.pending(gate)) {
                var release = DdcTenantIngressCatalogGate.readRelease(codec, gate, owner, desired.revision());
                if (release.attempt() != desired.attempt() || !release.policyProfileDigest().equals(profile)) {
                    throw DdcTenantIngressCatalogGate.conflict();
                }
            }
            steps.add(gate);
        }
        if (steps.isEmpty() || steps.stream().anyMatch(DdcTenantIngressCatalogGate::pending)
                    && !steps.stream().allMatch(DdcTenantIngressCatalogGate::pending)) {
            throw DdcTenantIngressCatalogGate.conflict();
        }
        return List.copyOf(steps);
    }

    private DdcPublishTaskBO verifyRecoveredRetry(long owner, DdcPublishTaskBO observed, int attempt, DdcPublishTaskBO recovered) {
        var config = requireDocument(findDocument(true).orElseThrow(() -> conflict(RETRY_CONFLICT)), owner);
        var desired = previous(config);
        requireCurrent(owner, config, recovered, desired, RETRY_CONFLICT);
        if (!Objects.equals(observed.getId(), recovered.getId()) || !observed.getChangeId().equals(recovered.getChangeId())
                || !Objects.equals(recovered.getAttemptCount(), attempt)
                || !Objects.equals(observed.getTargetVersion(), recovered.getTargetVersion())
                || !Objects.equals(observed.getResourceChecksum(), recovered.getResourceChecksum())
                || !Objects.equals(observed.getTimeoutMs(), recovered.getTimeoutMs())) {
            throw conflict(RETRY_CONFLICT);
        }
        readAccepted(desired);
        return recovered;
    }

    private void verifyReplay(long owner, DdcConfigItemBO config, AcceptedCommand command, DdcPublishTaskBO task) {
        var desired = previous(config);
        requireCurrent(owner, config, task, desired, REPLAY_CONFLICT);
        if (!command.changeId().equals(task.getChangeId()) || !Objects.equals(task.getTimeoutMs(), command.timeout())
                || desired.revision() != command.revision()
                || !desired.digest().equals(command.digest()) || !Objects.equals(task.getResourceChecksum(), command.checksum())) {
            throw conflict(REPLAY_CONFLICT);
        }
        readAccepted(desired);
    }

    private static void requireCurrent(long owner, DdcConfigItemBO config, DdcPublishTaskBO task,
            DdcTenantIngressDesiredBO desired, String error) {
        if (!isTenantIngress(task) || !Objects.equals(task.getTenantId(), owner)
                || !Objects.equals(task.getConfigItemId(), config.getId()) || !Objects.equals(task.getConfigId(), config.getPublicId())
                || !Objects.equals(task.getTargetVersion(), config.getPublishedVersion()) || desired == null
                || desired.configItemId() != config.getId() || desired.revision() != config.getPublishedVersion()
                || !desired.changeId().equals(task.getChangeId()) || !Objects.equals(desired.attempt(), task.getAttemptCount())
                || !desired.state().equals(task.getStatus())) {
            throw conflict(error);
        }
    }

    private Map<String, TenantBO> verifyHistory(DdcTenantIngressDocumentBO proposed, DdcTenantIngressDesiredBO previous,
            List<DdcTenantIngressIntentBO> intents) {
        var incoming = byTenantCode(proposed);
        var accepted = previous == null ? Map.<String, TenantBO>of() : byTenantCode(readAccepted(previous));
        var origins = byIntentCode(intents);
        if (!incoming.keySet().containsAll(accepted.keySet()) || !incoming.keySet().containsAll(origins.keySet())) {
            throw conflict(EXPLICIT_DISABLE_REQUIRED);
        }
        if (!accepted.keySet().equals(origins.keySet())) throw unavailable(UNAVAILABLE);

        for (TenantBO entry : proposed.tenants()) {
            var old = origins.get(entry.code());
            if (old == null && !entry.enabled() && "create".equals(entry.provisioning().mode())) {
                throw conflict("TENANT_INGRESS_CREATE_REQUIRES_ENABLED");
            }
            if (old != null && (!old.host().equals(entry.hostname()) || !old.authHost().equals("auth-" + entry.hostname())
                    || !old.mode().equals(entry.provisioning().mode())
                    || !Objects.equals(old.requestedAdoptId(), adoptedId(entry))
                    || !Objects.equals(old.initialAdminSubject(), entry.provisioning().initialAdminSubject()))) {
                throw conflict(OWNERSHIP_CONFLICT);
            }
        }
        return accepted;
    }

    private static Map<String, TenantBO> byTenantCode(DdcTenantIngressDocumentBO document) {
        return document.tenants().stream().collect(Collectors.toUnmodifiableMap(TenantBO::code, Function.identity()));
    }

    private static Map<String, DdcTenantIngressIntentBO> byIntentCode(List<DdcTenantIngressIntentBO> intents) {
        return intents.stream().collect(Collectors.toUnmodifiableMap(DdcTenantIngressIntentBO::code, Function.identity()));
    }

    private static Long adoptedId(TenantBO entry) {
        String identity = entry.provisioning().identityTenantId();
        return identity == null ? null : Long.valueOf(identity);
    }

    private DdcTenantIngressDesiredBO previous(DdcConfigItemBO item) {
        if (item == null || item.getPublishedVersion() == null) return null;
        return management.desired(item.getId(), item.getPublishedVersion()).orElseThrow(() -> unavailable(UNAVAILABLE));
    }

    private Optional<DdcConfigItemBO> findDocument(boolean lock) {
        return lock ? items.findForPublishByBizCodeAndEnvAndAppCodeAndResourceName(BIZ_CODE, ENV, APP_CODE, RESOURCE_NAME)
                : items.findByBizCodeAndEnvAndAppCodeAndResourceName(BIZ_CODE, ENV, APP_CODE, RESOURCE_NAME);
    }

    private static DdcConfigItemBO requireDocument(DdcConfigItemBO item, long owner) {
        if (!DdcTenantIngressAccessPolicy.isReservedDocument(item) || !NAMESPACE_CODE.equals(item.getNamespace())
                || !FORMAT.equals(item.getFormat()) || !Objects.equals(item.getTenantId(), owner)) {
            throw new DdcTenantIngressAccessPolicy.Forbidden();
        }
        if (item.getId() == null || item.getId() <= 0 || item.getPublicId() == null || item.getDeletedAt() != null
                || Boolean.TRUE.equals(item.getDeleted()) || !Boolean.TRUE.equals(item.getEnabled())) {
            throw conflict(STALE_WRITE);
        }
        return item;
    }

    private static void requireExpectedVersion(DdcConfigItemBO config, AcceptedCommand command) {
        if (!Objects.equals(config.getCurrentVersion(), command.revision() - 1)) throw conflict(STALE_WRITE);
    }

    private static DraftHead draftHead(DdcConfigItemBO item) {
        return new DraftHead(item.getId(), item.getPublicId(), item.getCurrentVersion(), item.getPublishedVersion(), item.getContent());
    }

    private AcceptedCommand acceptedCommand(DdcPublishRequest request) {
        if (request == null) throw new DdcTenantIngressException(400, INVALID_REQUEST);
        if (!DdcTenantIngressAccessPolicy.isReservedDocument(request.getBizCode(), request.getEnv(), request.getAppCode(),
                request.getResourceName()) || !FORMAT.equals(request.getFormat())) {
            throw new DdcTenantIngressAccessPolicy.Forbidden();
        }
        requireChangeId(request.getChangeId());
        Long expectedVersion = request.getExpectedVersion();
        long timeout = request.getTimeoutMs() == null ? properties.getPublish().getDefaultTimeoutMs() : request.getTimeoutMs();
        if (expectedVersion == null || expectedVersion <= 0 || expectedVersion == Long.MAX_VALUE
                || timeout <= 0 || timeout > properties.getPublish().getMaxTimeoutMs()) {
            throw new DdcTenantIngressException(400, INVALID_REQUEST);
        }
        String body = request.getContent();
        var document = documents.parse(body);
        ObjectNode envelope = envelope(DESIRED_KIND, document);
        return new AcceptedCommand(request.getChangeId(), expectedVersion + 1, timeout, body,
                DdcChecksum.resource(RESOURCE_NAME, FORMAT, body), document, envelope, codec.digest(envelope));
    }

    private static void requireChangeId(String changeId) {
        try {
            if (changeId != null && changeId.matches("[1-9][0-9]{0,18}") && Long.parseLong(changeId) > 0) return;
        } catch (NumberFormatException invalid) {
            throw new DdcTenantIngressException(400, INVALID_REQUEST);
        }
        throw new DdcTenantIngressException(400, INVALID_REQUEST);
    }

    private static ObjectNode envelope(String kind, DdcTenantIngressDocumentBO document) {
        var envelope = JsonNodeFactory.instance.objectNode().put("schemaVersion", 1).put("kind", kind);
        envelope.set("document", DdcConfigCanonicalJson.parse(document.canonicalJson().getBytes(StandardCharsets.UTF_8)));
        return envelope;
    }

    private static ObjectNode versionManifest(ObjectNode envelope) {
        // Existing configuration history requires a decimal string in manifest_json.
        return envelope.deepCopy().put("schemaVersion", "1");
    }

    private static ObjectNode evidence(String phase) {
        var evidence = JsonNodeFactory.instance.objectNode().put("schemaVersion", 1).put("kind", TASK_KIND).put("phase", phase);
        evidence.putArray("targets");
        return evidence;
    }

    private void enqueue(long owner, DdcPublishTaskBO task, DdcTenantIngressDocumentBO document, Instant occurredAt) {
        for (TenantBO entry : document.tenants()) {
            String id = DdcTenantIngressChangedEvent.eventId(owner, task.getChangeId(), task.getAttemptCount(), entry.code());
            var event = new DdcTenantIngressChangedEvent(id, DdcTenantIngressChangedEvent.SCHEMA_VERSION,
                    document.environment(), entry.code(), Long.toString(task.getTargetVersion()), occurredAt);
            enqueue(owner, event);
        }
    }

    private void enqueue(long owner, DdcTenantIngressChangedEvent event) {
        String channel = DdcTenantIngressChangedEvent.CHANNEL;
        outbox.enqueue(OutboxMessage.builder().messageId(event.eventId()).idempotencyKey(event.eventId()).channel(channel)
                .destination(event.environment() + "/" + event.bindingCode()).payload(event).contentType("application/json")
                .schemaVersion(Integer.toString(event.schemaVersion())).header("tenantId", Long.toString(owner))
                .header("eventType", channel).build());
    }

    private <T> T transact(Supplier<T> action) {
        T result = transaction.execute(status -> action.get());
        if (result == null) throw unavailable(UNAVAILABLE);
        return result;
    }

    private <T> T inspect(Supplier<T> read) {
        try {
            return transact(read);
        } catch (DataAccessException | TransactionException failure) {
            log.debug("Tenant ingress primary read failed");
            throw unavailable(UNAVAILABLE);
        }
    }

    private DdcPublishTaskBO commit(String changeId, Supplier<DdcPublishTaskBO> action,
            Function<DdcPublishTaskBO, DdcPublishTaskBO> verifyRecovery) {
        var callbackFinished = new AtomicBoolean();
        try {
            return transact(() -> {
                var task = action.get();
                callbackFinished.set(true);
                return task;
            });
        } catch (TransactionException | DataAccessException failure) {
            if (callbackFinished.get()) {
                Optional<DdcPublishTaskBO> committed;
                try {
                    committed = recovery.findCommitted(changeId);
                } catch (DataAccessException | TransactionException unavailable) {
                    throw unavailable(UNAVAILABLE);
                }
                if (committed.isPresent()) return verifyRecovery.apply(committed.get());
            }
            if (failure instanceof DuplicateKeyException || failure instanceof OptimisticLockingFailureException) {
                throw conflict(STALE_WRITE);
            }
            log.debug("Tenant ingress primary transaction failed");
            throw unavailable(UNAVAILABLE);
        } catch (OutboxException failure) {
            log.debug("Tenant ingress wake-up enqueue failed");
            throw unavailable(UNAVAILABLE);
        } catch (IllegalStateException failure) {
            if (OWNERSHIP_CONFLICT.equals(failure.getMessage()) || STALE_WRITE.equals(failure.getMessage())) {
                throw conflict(failure.getMessage());
            }
            log.debug("Tenant ingress primary write invariant failed");
            throw unavailable(UNAVAILABLE);
        }
    }

    private static void requireNoTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw unavailable(UNAVAILABLE);
    }

    private void recordAccepted(DdcPublishTaskBO task, Method source, long started) {
        operationLog.recordInTransaction(OperationLogEvent.builder().operationId(task.getChangeId()).moduleCode("CONFIG")
                .actionCode("TIANSHU_CONFIG_PUBLISH").resourceType("CONFIG").resourceId(task.getConfigId())
                .bizCode(BIZ_CODE).env(ENV).appCode(APP_CODE).phase(OperationLogPhaseEnum.COMMAND)
                .outcome(OperationLogOutcomeEnum.ACCEPTED).durationMs(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started))
                .details(JsonNodeFactory.instance.objectNode().put("changeId", task.getChangeId())
                        .put("targetRevision", Long.toString(task.getTargetVersion())).put("attempt", task.getAttemptCount()))
                .build(), source);
    }

    private static Method sourceMethod(String name, Class<?>... args) {
        try {
            return DdcTenantIngressPublicationService.class.getMethod(name, args);
        } catch (NoSuchMethodException unbound) {
            throw new IllegalStateException("TENANT_INGRESS_OPERATION_METHOD_INVALID", unbound);
        }
    }

    private static DdcTenantIngressException conflict(String code) {
        return new DdcTenantIngressException(409, code);
    }

    private static DdcTenantIngressException unavailable(String code) {
        return new DdcTenantIngressException(503, code);
    }

    private record AcceptedCommand(String changeId, long revision, long timeout, String body, String checksum,
                                   DdcTenantIngressDocumentBO document, ObjectNode envelope, String digest) { }

    private record DraftHead(long id, String publicId, Long currentVersion, Long publishedVersion, String content) { }

    private record Selection(DraftHead head, List<DdcTenantIngressIntentBO> intents, DdcPublishTaskBO replay) { }
}
