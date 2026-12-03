package top.egon.cola.component.tianshu.admin.service.ingress;

import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;

/** Phase 3 owner port. Every result is a canonical, authenticated owner receipt. */
public interface DdcTenantIngressProvisioningClient {
    String validateIdentity(DdcTenantIngressProvisionCommandBO command);

    String executeIdentity(DdcTenantIngressProvisionCommandBO command, String step);

    String executeAuthorization(DdcTenantIngressProvisionCommandBO command, String verifiedIdentityTenantId, String verifiedAdminSubject);

    default String executeAuthorization(DdcTenantIngressProvisionCommandBO command, String tenantId, String subject,
            String policyProfileDigest) {
        if (policyProfileDigest != null) {
            throw new DdcTenantIngressException(503, "TENANT_INGRESS_AUTHORIZATION_PROFILE_UNSUPPORTED");
        }
        return executeAuthorization(command, tenantId, subject);
    }
}
