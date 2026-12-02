package top.egon.cola.component.tianshu.admin.service.ingress;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcPublishTaskResult;
import top.egon.cola.component.tianshu.admin.model.vo.DdcPublishTaskResult.TargetResult;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigItemRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressManagementRepository;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import java.util.List;
import java.util.Objects;

/** Read-only, per-code receipt projection. Prepared owner facts do not imply a serving Route or Pod. */
@Slf4j
@Service("ddcTenantIngressTaskProjection")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressTaskProjection {
    @Qualifier("ddcConfigItemRepository") private final DdcConfigItemRepository items;
    @Qualifier("ddcTenantIngressManagementRepository") private final DdcTenantIngressManagementRepository management;
    @Qualifier("ddcTenantIngressAcceptedMaterialReader") private final DdcTenantIngressAcceptedMaterialReader accepted;

    public DdcPublishTaskResult project(DdcPublishTaskBO task, DdcTenantContextDTO context, DdcPublishTaskResult result) {
        try {
            if (!DdcTenantIngressProvisioningService.isIngress(task) || context == null
                    || !Objects.equals(context.tenantId(), task.getTenantId()) || task.getConfigItemId() == null
                    || task.getTargetVersion() == null || task.getTargetVersion() <= 0) throw unavailable();
            var item = items.findActiveById(task.getConfigItemId()).orElseThrow(DdcTenantIngressTaskProjection::unavailable);
            if (!Objects.equals(item.getTenantId(), task.getTenantId()) || !Objects.equals(item.getPublicId(), task.getConfigId())) throw unavailable();
            if (!Objects.equals(item.getPublishedVersion(), task.getTargetVersion())) return superseded(result, item.getPublishedVersion());
            var desired = management.desired(task.getConfigItemId(), task.getTargetVersion()).orElseThrow(DdcTenantIngressTaskProjection::unavailable);
            if (!desired.changeId().equals(task.getChangeId()) || !Objects.equals(task.getAttemptCount(), desired.attempt())) throw unavailable();
            var rows = management.steps(desired.changeId());
            var targets = accepted.read(desired).tenants().stream().map(tenant -> {
                var own = rows.stream().filter(row -> tenant.code().equals(row.code())).toList();
                var failed = own.stream().filter(row -> "FAILED".equals(row.state())).findFirst().orElse(null);
                boolean prepared = own.stream().anyMatch(row -> "READY".equals(row.step()) && "SUCCEEDED".equals(row.state()));
                boolean disabled = own.stream().anyMatch(row -> "DISABLED_LOCAL".equals(row.step()) && "SUCCEEDED".equals(row.state()));
                String reason = failed != null ? safeCode(failed.errorCode()) : prepared ? "TENANT_INGRESS_AWAITING_ROUTE_PROBE"
                        : disabled ? "TENANT_INGRESS_AWAITING_ROUTE_WITHDRAWAL" : "TENANT_INGRESS_PROVISIONING";
                return TargetResult.builder().targetBindingId(tenant.code()).targetRevision(Long.toString(desired.revision()))
                        .desiredRevision(Long.toString(desired.revision())).platformState(failed != null ? "PARTIAL_FAILURE" : "PENDING")
                        .rolloutState("UNKNOWN").processState(failed != null ? "PARTIAL_FAILURE" : "PENDING")
                        .reasonCode(reason).currentProcesses(List.of()).build();
            }).toList();
            result.setHistoryOnly(false).setTargets(targets).setDesiredRevision(Long.toString(desired.revision()))
                    .setPlatformState(targets.stream().anyMatch(target -> "PARTIAL_FAILURE".equals(target.getPlatformState())) ? "PARTIAL_FAILURE" : "PENDING")
                    .setRolloutState("UNKNOWN").setProcessState("FAILED".equals(task.getStatus()) ? "PARTIAL_FAILURE" : "PENDING")
                    .setObservedAt(null).setObservationValidUntil(null).setReasonCode(targets.stream().map(TargetResult::getReasonCode).findFirst().orElse("TENANT_INGRESS_PROVISIONING"));
            var finalItem = items.findActiveById(task.getConfigItemId()).orElseThrow(DdcTenantIngressTaskProjection::unavailable);
            if (!Objects.equals(finalItem.getPublishedVersion(), task.getTargetVersion())) return superseded(result, finalItem.getPublishedVersion());
            return result;
        } catch (RuntimeException invalid) {
            return result.setTargets(List.of()).setPlatformState("UNKNOWN").setRolloutState("UNKNOWN").setProcessState("UNKNOWN")
                    .setObservedAt(null).setObservationValidUntil(null).setReasonCode("TENANT_INGRESS_PROGRESS_UNAVAILABLE");
        }
    }
    private static DdcPublishTaskResult superseded(DdcPublishTaskResult result, Long revision) {
        return result.setTargets(List.of()).setDesiredRevision(revision == null ? null : revision.toString())
                .setPlatformState("SUPERSEDED").setRolloutState("SUPERSEDED").setProcessState("SUPERSEDED")
                .setObservedAt(null).setObservationValidUntil(null).setReasonCode("TENANT_INGRESS_SUPERSEDED");
    }
    private static IllegalStateException unavailable() { return new IllegalStateException("TENANT_INGRESS_PROGRESS_UNAVAILABLE"); }
    private static String safeCode(String code) { return code != null && code.matches("[A-Z][A-Z0-9_]{0,63}") ? code : "TENANT_INGRESS_OWNER_UNAVAILABLE"; }
}
