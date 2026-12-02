package top.egon.cola.component.tianshu.admin.model.bo;

import java.util.List;
import java.util.Objects;

/** Frozen, schema-validated input facts for an accepted tenant ingress intent. */
public record DdcTenantIngressDocumentBO(
        String environment, String domainSuffix, List<TenantBO> tenants, String canonicalJson, String digest
) {
    public DdcTenantIngressDocumentBO {
        Objects.requireNonNull(environment);
        Objects.requireNonNull(domainSuffix);
        tenants = List.copyOf(tenants);
        Objects.requireNonNull(canonicalJson);
        Objects.requireNonNull(digest);
    }

    public record TenantBO(String code, String name, String hostname, boolean enabled,
                           ProvisioningBO provisioning, List<String> applications) {
        public TenantBO {
            Objects.requireNonNull(code);
            Objects.requireNonNull(name);
            Objects.requireNonNull(hostname);
            Objects.requireNonNull(provisioning);
            applications = List.copyOf(applications);
        }
    }

    public record ProvisioningBO(String mode, String initialAdminSubject, String identityTenantId) {
        public ProvisioningBO {
            Objects.requireNonNull(mode);
        }
    }
}
