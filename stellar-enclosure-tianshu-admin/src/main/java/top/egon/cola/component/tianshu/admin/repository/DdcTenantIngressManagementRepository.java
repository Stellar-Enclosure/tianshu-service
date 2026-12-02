package top.egon.cola.component.tianshu.admin.repository;

import com.fasterxml.jackson.databind.JsonNode;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.PublicationSnapshotBO;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Persistence used inside the control tenant's local configuration and publish transactions. */
public interface DdcTenantIngressManagementRepository {
    String STALE_WRITE = "TENANT_INGRESS_STALE_WRITE";
    String OWNERSHIP_CONFLICT = "TENANT_INGRESS_OWNERSHIP_CONFLICT";
    String STEP_REQUEST_CONFLICT = "TENANT_INGRESS_STEP_REQUEST_CONFLICT";
    String SNAPSHOT_CAPACITY = "TENANT_INGRESS_SNAPSHOT_CAPACITY";
    int MAX_RETAINED_SNAPSHOTS = 1_000;

    List<DdcTenantIngressIntentBO> intents(String environment);

    List<DdcTenantIngressIntentBO> lockIntents(String environment);

    Optional<DdcTenantIngressDesiredBO> desired(long configItemId, long revision);

    DdcTenantIngressIntentBO reserveIntent(ReserveIntentCommand command);

    DdcTenantIngressDesiredBO acceptDesired(AcceptDesiredCommand command);

    DdcTenantIngressIntentBO attachIdentity(DdcTenantIngressIntentBO intent, long identityTenantId);

    DdcTenantIngressIntentBO advanceIntentFence(DdcTenantIngressIntentBO intent, boolean revoked);

    Optional<DdcTenantIngressStepBO> step(String changeId, String code, String step);

    List<DdcTenantIngressStepBO> steps(String changeId);

    DdcTenantIngressStepBO beginStep(String changeId, String code, String step, String requestDigest);

    DdcTenantIngressStepBO completeStep(DdcTenantIngressStepBO step, String canonicalResult);

    DdcTenantIngressStepBO failStep(DdcTenantIngressStepBO step, String errorCode);

    DdcTenantIngressDesiredBO changeDesiredState(DdcTenantIngressDesiredBO desired, String state, int attempt);

    long retainedSnapshotCount(String environment);

    void sealSnapshot(DdcTenantIngressIntentBO intent, DdcTenantIngressDesiredBO desired, String canonicalJson, String digest);

    List<PublicationSnapshotBO> publicationSnapshots(String environment, long revision);

    Optional<PublicationSnapshotBO> lockPublicationSnapshot(DdcTenantIngressIntentBO intent, long revision);

    void promotePublicationSnapshot(PublicationSnapshotBO snapshot);

    void stopSnapshotRenewal(PublicationSnapshotBO snapshot);

    void observeSnapshotDrain(PublicationSnapshotBO snapshot);

    void retirePublicationSnapshot(PublicationSnapshotBO snapshot);

    boolean finishRouteTask(DdcPublishTaskBO task, String state, JsonNode evidence, int passed, int failed,
                            LocalDateTime changedAt);

    boolean updateTask(DdcPublishTaskBO task, String state, JsonNode evidence, String failureStage, LocalDateTime changedAt);

    boolean retryTask(DdcPublishTaskBO task, LocalDateTime changedAt);

    record ReserveIntentCommand(String environment, String code, String host, String authHost, String mode,
                                Long requestedAdoptId, String initialAdminSubject, String originChangeId,
                                long originRevision, String originDigest, String originDefinition) {
    }

    record AcceptDesiredCommand(long configItemId, long revision, String changeId, String material, String digest) {
    }
}
