package top.egon.cola.component.tianshu.admin.security.ingress;

import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantAdminProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;

public final class DdcTenantIngressScopeTestFixture {
    private DdcTenantIngressScopeTestFixture() {
    }

    public static DdcTenantIngressAccessPolicy controlScopePolicy() {
        var registry = new DdcTenantRegistry(new DdcTenantAdminProperties());
        registry.initialize();
        return controlScopePolicy(registry);
    }

    public static DdcTenantIngressAccessPolicy controlScopePolicy(DdcTenantRegistry registry) {
        return new DdcTenantIngressAccessPolicy(new DdcTenantIngressControlProperties(
                Long.valueOf(DdcTenantIngressProperties.CONTROL_OWNER)), registry);
    }
}
