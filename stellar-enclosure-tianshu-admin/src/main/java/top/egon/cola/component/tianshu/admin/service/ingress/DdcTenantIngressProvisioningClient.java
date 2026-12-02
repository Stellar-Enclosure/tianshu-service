package top.egon.cola.component.tianshu.admin.service.ingress;

import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;

/** Phase 3 owner port. Every result is a canonical, authenticated owner receipt. */
public interface DdcTenantIngressProvisioningClient {
    String validateIdentity(DdcTenantIngressProvisionCommandBO command);

    String executeIdentity(DdcTenantIngressProvisionCommandBO command, String step);

    String executeAuthorization(DdcTenantIngressProvisionCommandBO command, String verifiedIdentityTenantId, String verifiedAdminSubject);
}
