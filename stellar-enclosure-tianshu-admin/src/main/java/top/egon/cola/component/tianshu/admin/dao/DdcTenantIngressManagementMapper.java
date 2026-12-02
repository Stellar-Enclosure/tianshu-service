package top.egon.cola.component.tianshu.admin.dao;

import com.fasterxml.jackson.databind.JsonNode;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressDesiredPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressIntentPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressManagementBindingPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressSnapshotPO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressStepPO;

import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.PublicationSnapshotBO;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface DdcTenantIngressManagementMapper extends EgonColaMapper<DdcTenantIngressIntentPO> {
    @Override
    default DdcTenantIngressIntentPO selectActiveById(Serializable id) {
        throw new UnsupportedOperationException("TENANT_INGRESS_MANAGEMENT_NAMED_QUERY_REQUIRED");
    }

    @Override
    default List<DdcTenantIngressIntentPO> selectActiveByIds(Collection<? extends Serializable> ids) {
        throw new UnsupportedOperationException("TENANT_INGRESS_MANAGEMENT_NAMED_QUERY_REQUIRED");
    }

    @Override
    default int deleteVersionedById(DdcTenantIngressIntentPO entity) {
        throw new UnsupportedOperationException("TENANT_INGRESS_INTENT_IMMUTABLE");
    }

    @Override
    default int restoreVersionedById(DdcTenantIngressIntentPO entity) {
        throw new UnsupportedOperationException("TENANT_INGRESS_INTENT_IMMUTABLE");
    }

    List<DdcTenantIngressIntentPO> selectIntents(@Param("tenantId") long tenantId, @Param("environment") String environment);

    List<DdcTenantIngressIntentPO> lockIntents(@Param("tenantId") long tenantId, @Param("environment") String environment);

    DdcTenantIngressIntentPO lockIntent(@Param("tenantId") long tenantId, @Param("id") long id);

    int insertIntent(@Param("row") DdcTenantIngressIntentPO row);

    int attachIdentity(@Param("context") WriteContextBO context, @Param("intent") DdcTenantIngressIntentBO intent,
                       @Param("identityTenantId") long identityTenantId);

    int advanceIntentFence(@Param("context") WriteContextBO context, @Param("intent") DdcTenantIngressIntentBO intent,
                           @Param("revoked") boolean revoked);

    DdcTenantIngressDesiredPO selectDesired(@Param("tenantId") long tenantId, @Param("configItemId") long configItemId,
                                            @Param("revision") long revision);

    AcceptedHeadBO lockAcceptedHead(@Param("tenantId") long tenantId, @Param("changeId") String changeId);

    AcceptedHeadBO lockRouteAcceptedHead(@Param("tenantId") long tenantId, @Param("changeId") String changeId);

    int insertDesired(@Param("row") DdcTenantIngressDesiredPO row);

    int updateDesired(@Param("context") WriteContextBO context, @Param("desired") DdcTenantIngressDesiredBO desired,
                      @Param("state") String state, @Param("attempt") int attempt);

    DdcTenantIngressStepPO selectStep(@Param("tenantId") long tenantId, @Param("changeId") String changeId,
                                     @Param("code") String code, @Param("step") String step);

    List<DdcTenantIngressStepPO> selectSteps(@Param("tenantId") long tenantId, @Param("changeId") String changeId);

    int insertStep(@Param("row") DdcTenantIngressStepPO row);

    int restartStep(@Param("context") WriteContextBO context, @Param("step") DdcTenantIngressStepBO step);

    int finishStep(@Param("context") WriteContextBO context, @Param("step") DdcTenantIngressStepBO step,
                   @Param("state") String state, @Param("result") String result, @Param("errorCode") String errorCode);

    DdcTenantIngressManagementBindingPO lockBinding(@Param("tenantId") long tenantId,
                                                      @Param("environment") String environment,
                                                      @Param("host") String host);

    int insertBinding(@Param("row") DdcTenantIngressManagementBindingPO row);

    int advanceBindingFence(@Param("context") WriteContextBO context, @Param("id") long id,
                            @Param("fence") long fence, @Param("version") long version,
                            @Param("revoked") boolean revoked);

    long countRetainedSnapshots(@Param("tenantId") long tenantId, @Param("environment") String environment);

    DdcTenantIngressSnapshotPO selectSnapshot(@Param("tenantId") long tenantId, @Param("bindingId") long bindingId,
                                             @Param("revision") long revision);

    int insertPreparedSnapshot(@Param("row") DdcTenantIngressSnapshotPO row);

    List<PublicationSnapshotBO> selectPublicationSnapshots(@Param("tenantId") long tenantId,
            @Param("environment") String environment, @Param("revision") long revision);

    int promotePublicationSnapshot(@Param("context") WriteContextBO context, @Param("snapshot") PublicationSnapshotBO snapshot);

    int stopSnapshotRenewal(@Param("context") WriteContextBO context, @Param("snapshot") PublicationSnapshotBO snapshot);

    int observeSnapshotDrain(@Param("context") WriteContextBO context, @Param("snapshot") PublicationSnapshotBO snapshot);

    int retirePublicationSnapshot(@Param("context") WriteContextBO context, @Param("snapshot") PublicationSnapshotBO snapshot);

    int finishRouteTask(@Param("context") WriteContextBO context, @Param("task") DdcPublishTaskBO task,
                        @Param("state") String state, @Param("evidence") JsonNode evidence,
                        @Param("passed") int passed, @Param("failed") int failed, @Param("changedAt") LocalDateTime changedAt);

    int updateTask(@Param("context") WriteContextBO context, @Param("task") DdcPublishTaskBO task,
                   @Param("state") String state, @Param("evidence") JsonNode evidence,
                   @Param("failureStage") String failureStage, @Param("changedAt") LocalDateTime changedAt);

    int retryTask(@Param("context") WriteContextBO context, @Param("task") DdcPublishTaskBO task,
                  @Param("changedAt") LocalDateTime changedAt);

    record WriteContextBO(long tenantId, String actor, Instant now) {
    }

    record AcceptedHeadBO(long id, long configItemId, long revision, int attempt, long version) {
    }
}
