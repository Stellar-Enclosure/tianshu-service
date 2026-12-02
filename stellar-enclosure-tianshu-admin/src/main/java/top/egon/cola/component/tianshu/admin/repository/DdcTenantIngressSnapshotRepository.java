package top.egon.cola.component.tianshu.admin.repository;

import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.KnownRevisionBO;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public interface DdcTenantIngressSnapshotRepository {
    /** Tenant authority time from the same verified physical PRIMARY transaction. */
    Instant primaryObservedAt();

    List<DdcTenantIngressLeaseRowBO> readPrimaryBatch(String environment, Set<String> allowedApps,
                                                      List<KnownRevisionBO> known, int maxRows);
}
