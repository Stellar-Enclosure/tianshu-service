package top.egon.cola.component.tianshu.admin.repository.impl;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.component.common.mybatis.extension.EgonColaRepository;
import top.egon.cola.component.common.mybatis.model.EgonColaIdentifierGenerator;
import top.egon.cola.component.common.mybatis.model.EgonModel;
import top.egon.cola.component.tianshu.admin.dao.DdcTenantIngressManagementMapper;
import top.egon.cola.component.tianshu.admin.dao.DdcTenantIngressManagementMapper.AcceptedHeadBO;
import top.egon.cola.component.tianshu.admin.dao.DdcTenantIngressManagementMapper.WriteContextBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.PublicationSnapshotBO;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressDesiredConverter;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressIntentConverter;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressStepConverter;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressDesiredPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressIntentPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressManagementBindingPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressSnapshotPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressStepPO;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Repository("ddcTenantIngressManagementRepository")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressManagementRepositoryImpl
        extends EgonColaRepository<DdcTenantIngressManagementMapper, DdcTenantIngressIntentPO>
        implements DdcTenantIngressManagementRepository {
    @Qualifier("ddcTenantIngressManagementMapper") private final DdcTenantIngressManagementMapper mapper;
    @Qualifier("ddcTenantIngressIntentConverterImpl") private final DdcTenantIngressIntentConverter intents;
    @Qualifier("ddcTenantIngressDesiredConverterImpl") private final DdcTenantIngressDesiredConverter desired;
    @Qualifier("ddcTenantIngressStepConverterImpl") private final DdcTenantIngressStepConverter steps;
    @Qualifier("egon.cola.component.mybatis-plus-top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties")
    private final EgonColaMybatisPlusProperties properties;
    @Qualifier("egonColaIdentifierGenerator") private final EgonColaIdentifierGenerator identifiers;

    @Override public DdcTenantIngressManagementMapper getBaseMapper() { return mapper; }
    @Override protected EgonColaMybatisPlusProperties getProperties() { return properties; }

    @Override
    public List<DdcTenantIngressIntentBO> intents(String environment) {
        return List.copyOf(intents.toTargetList(mapper.selectIntents(tenantId(), environment)));
    }

    @Override
    public List<DdcTenantIngressIntentBO> lockIntents(String environment) {
        requireWriteTransaction();
        return List.copyOf(intents.toTargetList(mapper.lockIntents(tenantId(), environment)));
    }

    @Override
    public Optional<DdcTenantIngressDesiredBO> desired(long configItemId, long revision) {
        return Optional.ofNullable(mapper.selectDesired(tenantId(), configItemId, revision)).map(desired::toTarget);
    }

    @Override
    public DdcTenantIngressIntentBO reserveIntent(ReserveIntentCommand command) {
        var context = writeContext();
        var existing = mapper.lockBinding(context.tenantId(), command.environment(), command.host());
        if (existing != null && (!"adopt".equals(command.mode())
                || !Objects.equals(command.requestedAdoptId(), existing.getIdentityTenantId()))) {
            throw new IllegalStateException(OWNERSHIP_CONFLICT);
        }
        var row = DdcTenantIngressIntentPO.builder()
                .environment(command.environment()).code(command.code()).host(command.host()).authHost(command.authHost())
                .mode(command.mode()).requestedAdoptId(command.requestedAdoptId()).initialAdminSubject(command.initialAdminSubject())
                .originChangeId(command.originChangeId()).originRevision(command.originRevision())
                .originDigest(command.originDigest()).originDefinition(command.originDefinition())
                .fence(existing == null ? 1L : existing.getFence()).revoked(existing != null && existing.getRevoked()).build();
        prepareInsert(row, context);
        if (mapper.insertIntent(row) != 1) throw new IllegalStateException(OWNERSHIP_CONFLICT);
        return intents.toTarget(row);
    }

    @Override
    public DdcTenantIngressDesiredBO acceptDesired(AcceptDesiredCommand command) {
        var context = writeContext();
        var row = DdcTenantIngressDesiredPO.builder().configItemId(command.configItemId()).revision(command.revision())
                .changeId(command.changeId()).material(command.material()).digest(command.digest())
                .state("PUBLISHING").attempt(1).build();
        prepareInsert(row, context);
        requireApplied(mapper.insertDesired(row));
        return desired.toTarget(row);
    }

    @Override
    public DdcTenantIngressIntentBO attachIdentity(DdcTenantIngressIntentBO intent, long identityTenantId) {
        var context = writeContext();
        if (identityTenantId <= 0 || intent.requestedAdoptId() != null && intent.requestedAdoptId() != identityTenantId) {
            throw new IllegalStateException(OWNERSHIP_CONFLICT);
        }
        if (intent.identityTenantId() != null) {
            var current = requireLockedIntent(context.tenantId(), intent);
            if (current.identityTenantId() != identityTenantId) throw new IllegalStateException(OWNERSHIP_CONFLICT);
            return current;
        }
        requireApplied(mapper.attachIdentity(context, intent, identityTenantId));
        return readLockedIntent(context.tenantId(), intent.id());
    }

    @Override
    public DdcTenantIngressIntentBO advanceIntentFence(DdcTenantIngressIntentBO intent, boolean revoked) {
        var context = writeContext();
        var current = requireLockedIntent(context.tenantId(), intent);
        var binding = mapper.lockBinding(context.tenantId(), current.environment(), current.host());
        if (binding != null) requireMatchingBinding(current, binding);
        requireApplied(mapper.advanceIntentFence(context, current, revoked));
        if (binding != null) {
            requireApplied(mapper.advanceBindingFence(context, binding.getId(), binding.getFence(), binding.getVersion(), revoked));
        }
        return readLockedIntent(context.tenantId(), current.id());
    }

    @Override
    public Optional<DdcTenantIngressStepBO> step(String changeId, String code, String step) {
        return Optional.ofNullable(mapper.selectStep(tenantId(), changeId, code, step)).map(steps::toTarget);
    }

    @Override
    public List<DdcTenantIngressStepBO> steps(String changeId) {
        return List.copyOf(steps.toTargetList(mapper.selectSteps(tenantId(), changeId)));
    }

    @Override
    public DdcTenantIngressStepBO beginStep(String changeId, String code, String step, String requestDigest) {
        var context = writeContext();
        lockAcceptedHead(context.tenantId(), changeId);
        var existing = step(changeId, code, step);
        if (existing.isEmpty()) {
            var row = DdcTenantIngressStepPO.builder().changeId(changeId).code(code).step(step)
                    .requestDigest(requestDigest).state("PENDING").build();
            prepareInsert(row, context);
            requireApplied(mapper.insertStep(row));
            return steps.toTarget(row);
        }
        var current = existing.orElseThrow();
        if (!current.requestDigest().equals(requestDigest)) throw new IllegalStateException(STEP_REQUEST_CONFLICT);
        if (!"FAILED".equals(current.state())) return current;
        requireApplied(mapper.restartStep(context, current));
        return reloadStep(current);
    }

    @Override
    public DdcTenantIngressStepBO completeStep(DdcTenantIngressStepBO step, String canonicalResult) {
        return finishStep(step, "SUCCEEDED", canonicalResult, null);
    }

    @Override
    public DdcTenantIngressStepBO failStep(DdcTenantIngressStepBO step, String errorCode) {
        return finishStep(step, "FAILED", null, errorCode);
    }

    private DdcTenantIngressStepBO finishStep(DdcTenantIngressStepBO step, String state, String result, String errorCode) {
        var context = writeContext();
        lockAcceptedHead(context.tenantId(), step.changeId());
        requireApplied(mapper.finishStep(context, step, state, result, errorCode));
        return reloadStep(step);
    }

    @Override
    public DdcTenantIngressDesiredBO changeDesiredState(DdcTenantIngressDesiredBO previous, String state, int attempt) {
        var context = writeContext();
        if ("SUCCESS".equals(previous.state()) || "SUCCESS".equals(state)) {
            requireExpectedHead(mapper.lockRouteAcceptedHead(context.tenantId(), previous.changeId()), previous);
        } else if (!"SUPERSEDED".equals(state)) {
            requireExpectedHead(context.tenantId(), previous);
        }
        requireApplied(mapper.updateDesired(context, previous, state, attempt));
        return desired(previous.configItemId(), previous.revision()).orElseThrow(DdcTenantIngressManagementRepositoryImpl::stale);
    }

    @Override
    public long retainedSnapshotCount(String environment) {
        return mapper.countRetainedSnapshots(tenantId(), environment);
    }

    @Override
    public void sealSnapshot(DdcTenantIngressIntentBO intent, DdcTenantIngressDesiredBO expected, String canonicalJson, String digest) {
        var context = writeContext();
        requireExpectedHead(context.tenantId(), expected);
        var current = requireLockedIntent(context.tenantId(), intent);
        if (current.revoked() || current.identityTenantId() == null || current.identityTenantId() <= 0) throw stale();

        var binding = mapper.lockBinding(context.tenantId(), current.environment(), current.host());
        if (binding != null) {
            requireMatchingBinding(current, binding);
            var existing = mapper.selectSnapshot(context.tenantId(), binding.getId(), expected.revision());
            if (existing != null) {
                if (existing.getFence() != current.fence() || "REVOKED".equals(existing.getState())
                        || !digest.equals(existing.getDigest()) || !canonicalJson.equals(existing.getMaterial())) throw stale();
                return;
            }
        }
        if (retainedSnapshotCount(current.environment()) >= MAX_RETAINED_SNAPSHOTS) {
            throw new IllegalStateException(SNAPSHOT_CAPACITY);
        }
        if (binding == null) {
            binding = DdcTenantIngressManagementBindingPO.builder().environment(current.environment()).host(current.host())
                    .identityTenantId(current.identityTenantId()).fence(current.fence()).revoked(false).build();
            prepareInsert(binding, context);
            requireApplied(mapper.insertBinding(binding));
        }
        var snapshot = DdcTenantIngressSnapshotPO.builder().bindingId(binding.getId()).revision(expected.revision())
                .fence(current.fence()).material(canonicalJson).digest(digest).state("PREPARED").build();
        prepareInsert(snapshot, context);
        requireApplied(mapper.insertPreparedSnapshot(snapshot));
    }

    @Override
    public List<PublicationSnapshotBO> publicationSnapshots(String environment, long revision) {
        var values = mapper.selectPublicationSnapshots(tenantId(), environment, revision);
        if (values.size() > MAX_RETAINED_SNAPSHOTS) throw new IllegalStateException(SNAPSHOT_CAPACITY);
        return List.copyOf(values);
    }

    @Override
    public Optional<PublicationSnapshotBO> lockPublicationSnapshot(DdcTenantIngressIntentBO intent, long revision) {
        var context = writeContext();
        var current = requireLockedIntent(context.tenantId(), intent);
        var binding = mapper.lockBinding(context.tenantId(), current.environment(), current.host());
        if (binding == null) return Optional.empty();
        requireMatchingBinding(current, binding);
        var snapshot = mapper.selectSnapshot(context.tenantId(), binding.getId(), revision);
        return Optional.ofNullable(snapshot).map(row -> new PublicationSnapshotBO(row.getId(), row.getBindingId(),
                binding.getIdentityTenantId(), binding.getHost(), row.getRevision(), row.getFence(), binding.getFence(),
                binding.getRevoked(), row.getDigest(), row.getMaterial(), row.getState(), row.getVersion(),
                row.getDrainObservedAt(), row.getRetiredAt()));
    }

    @Override
    public void promotePublicationSnapshot(PublicationSnapshotBO snapshot) {
        var context = writeContext();
        if (snapshot.logicallyRevoked() || snapshot.retiredAt() != null) throw stale();
        if ("SERVING".equals(snapshot.state())) return;
        requireApplied(mapper.promotePublicationSnapshot(context, snapshot));
    }

    @Override
    public void stopSnapshotRenewal(PublicationSnapshotBO snapshot) {
        requireApplied(mapper.stopSnapshotRenewal(writeContext(), snapshot));
    }

    @Override
    public void observeSnapshotDrain(PublicationSnapshotBO snapshot) {
        requireApplied(mapper.observeSnapshotDrain(writeContext(), snapshot));
    }

    @Override
    public void retirePublicationSnapshot(PublicationSnapshotBO snapshot) {
        requireApplied(mapper.retirePublicationSnapshot(writeContext(), snapshot));
    }

    @Override
    public boolean finishRouteTask(DdcPublishTaskBO task, String state, JsonNode evidence, int passed, int failed,
                                   LocalDateTime changedAt) {
        var context = writeContext();
        var head = mapper.lockRouteAcceptedHead(context.tenantId(), task.getChangeId());
        return head != null && Objects.equals(head.configItemId(), task.getConfigItemId())
                && Objects.equals(head.revision(), task.getTargetVersion()) && task.getAttemptCount() == head.attempt()
                && mapper.finishRouteTask(context, task, state, evidence, passed, failed, changedAt) == 1;
    }

    @Override
    public boolean updateTask(DdcPublishTaskBO task, String state, JsonNode evidence, String failureStage, LocalDateTime changedAt) {
        var context = writeContext();
        if (evidence == null || !"TENANT_INGRESS".equals(evidence.path("kind").textValue())) return false;
        if (!"SUPERSEDED".equals(state) && !taskIsCurrent(context.tenantId(), task)) return false;
        return mapper.updateTask(context, task, state, evidence, failureStage, changedAt) == 1;
    }

    @Override
    public boolean retryTask(DdcPublishTaskBO task, LocalDateTime changedAt) {
        var context = writeContext();
        return taskIsCurrent(context.tenantId(), task) && mapper.retryTask(context, task, changedAt) == 1;
    }

    private boolean taskIsCurrent(long owner, DdcPublishTaskBO task) {
        var head = mapper.lockAcceptedHead(owner, task.getChangeId());
        return head != null && Objects.equals(head.configItemId(), task.getConfigItemId())
                && Objects.equals(head.revision(), task.getTargetVersion());
    }

    private DdcTenantIngressStepBO reloadStep(DdcTenantIngressStepBO expected) {
        return step(expected.changeId(), expected.code(), expected.step())
                .orElseThrow(DdcTenantIngressManagementRepositoryImpl::stale);
    }

    private AcceptedHeadBO lockAcceptedHead(long owner, String changeId) {
        var head = mapper.lockAcceptedHead(owner, changeId);
        if (head == null) throw stale();
        return head;
    }

    private void requireExpectedHead(long owner, DdcTenantIngressDesiredBO expected) {
        requireExpectedHead(lockAcceptedHead(owner, expected.changeId()), expected);
    }

    private static void requireExpectedHead(AcceptedHeadBO head, DdcTenantIngressDesiredBO expected) {
        if (head == null || head.id() != expected.id() || head.version() != expected.version()
                || head.attempt() != expected.attempt()) throw stale();
    }

    private DdcTenantIngressIntentBO requireLockedIntent(long owner, DdcTenantIngressIntentBO expected) {
        var current = readLockedIntent(owner, expected.id());
        if (current.version() != expected.version() || current.fence() != expected.fence()) throw stale();
        return current;
    }

    private DdcTenantIngressIntentBO readLockedIntent(long owner, long id) {
        var current = mapper.lockIntent(owner, id);
        if (current == null) throw stale();
        return intents.toTarget(current);
    }

    private void requireMatchingBinding(DdcTenantIngressIntentBO intent, DdcTenantIngressManagementBindingPO binding) {
        Long expected = intent.identityTenantId() == null ? intent.requestedAdoptId() : intent.identityTenantId();
        if (!Objects.equals(expected, binding.getIdentityTenantId())) throw new IllegalStateException(OWNERSHIP_CONFLICT);
        if (binding.getFence() != intent.fence() || binding.getRevoked() != intent.revoked()) throw stale();
    }

    private static void requireWriteTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("TENANT_INGRESS_WRITE_TRANSACTION_REQUIRED");
        }
    }

    private static long tenantId() {
        return EgonColaTenantIdProvider.currentTenantId();
    }

    private static WriteContextBO writeContext() {
        requireWriteTransaction();
        String actor = MDC.get("userId");
        if (actor == null || actor.isBlank()) throw new IllegalStateException("TIANSHU_AUDIT_ACTOR_REQUIRED");
        return new WriteContextBO(tenantId(), actor, Instant.now().truncatedTo(ChronoUnit.MICROS));
    }

    private <T extends EgonModel<T>> void prepareInsert(T row, WriteContextBO context) {
        row.setId(identifiers.nextId(row)).setTenantId(context.tenantId()).setOrgId(0L).setDeptId(0L).setVersion(0L)
                .setCreateUserId(context.actor()).setCreateTime(context.now())
                .setUpdateUserId(context.actor()).setUpdateTime(context.now());
    }

    private static void requireApplied(int affected) {
        if (affected != 1) throw stale();
    }

    private static IllegalStateException stale() {
        return new IllegalStateException(STALE_WRITE);
    }
}
