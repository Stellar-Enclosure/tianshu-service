package top.egon.cola.component.tianshu.admin.config;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceTokenContext;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceTokenRequest;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressFormats;

/** Deployment settings for the two exact owner destinations and public workbench metadata. */
@ConfigurationProperties(prefix = DdcTenantIngressProvisioningProperties.PREFIX, ignoreUnknownFields = false)
public record DdcTenantIngressProvisioningProperties(
        boolean enabled, EndpointBO identityEndpoint, EndpointBO authorizationEndpoint,
        String portalEnvironment, String permissionNamespace, String permissionEnvironment,
        Map<String, WorkbenchBO> workbenches, Set<String> catalogGatedBindings, Instant catalogGateExpiresAt,
        String authorizationPolicyProfileDigest) {

    public static final String PREFIX = "egon.cola.component.tianshu.tenant-ingress.provisioning";
    public static final String IDENTITY_EXECUTE = "/internal/v1/tenant-ingress/identity-provisions:execute";
    public static final String IDENTITY_VALIDATE = "/internal/v1/tenant-ingress/identity-provisions:validate";
    public static final String AUTHORIZATION_EXECUTE = "/internal/v1/tenant-ingress/authorization-provisions:execute";
    public static final String IDENTITY_SCOPE = "service:tenant-ingress:identity-provision";
    public static final String AUTHORIZATION_SCOPE = "service:tenant-ingress:authorization-execute";
    public static final int AUTHORIZATION_POLICY_PROFILE_VERSION = 2;
    private static final Set<String> CHILDREN = Set.of("tianquan-jianshen", "tianshu", "yuheng");

    @ConstructorBinding
    public DdcTenantIngressProvisioningProperties {
        workbenches = workbenches == null ? Map.of() : Map.copyOf(workbenches);
        catalogGatedBindings = catalogGatedBindings == null ? Set.of() : Set.copyOf(catalogGatedBindings);
        if (catalogGatedBindings.isEmpty()) {
            if (catalogGateExpiresAt != null || authorizationPolicyProfileDigest != null) throw invalid();
        } else if (!enabled || !Set.of("test1", "test2").equals(catalogGatedBindings) || catalogGateExpiresAt == null
                || authorizationPolicyProfileDigest != null && !authorizationPolicyProfileDigest.matches("[0-9a-f]{64}")) {
            throw invalid();
        }
        if (enabled) {
            if (identityEndpoint == null || authorizationEndpoint == null
                    || !metadataCode(portalEnvironment) || !metadataCode(permissionNamespace)
                    || !metadataCode(permissionEnvironment) || !CHILDREN.containsAll(workbenches.keySet())) {
                throw invalid();
            }
            identityEndpoint.validate(IDENTITY_EXECUTE, IDENTITY_SCOPE);
            authorizationEndpoint.validate(AUTHORIZATION_EXECUTE, AUTHORIZATION_SCOPE);
            workbenches.values().forEach(WorkbenchBO::validate);
        }
    }

    public DdcTenantIngressProvisioningProperties(boolean enabled, EndpointBO identityEndpoint, EndpointBO authorizationEndpoint,
            String portalEnvironment, String permissionNamespace, String permissionEnvironment, Map<String, WorkbenchBO> workbenches) {
        this(enabled, identityEndpoint, authorizationEndpoint, portalEnvironment, permissionNamespace, permissionEnvironment,
                workbenches, Set.of(), null, null);
    }

    public record EndpointBO(URI url, String registrationId, String appId, URI issuer, URI audience,
            ServiceTokenContext context, String tenantId) {
        public IdpServiceTokenRequest tokenRequest(String scope) {
            return new IdpServiceTokenRequest(registrationId, appId, audience, context, tenantId, Set.of(scope));
        }

        private void validate(String path, String scope) {
            if (!secure(url) || !path.equals(url.getRawPath()) || !secure(issuer) || !secure(audience)
                    || !metadataCode(registrationId) || !metadataCode(appId) || context == null) {
                throw invalid();
            }
            if (context == ServiceTokenContext.PLATFORM) {
                if (tenantId != null || !"/platform".equals(issuer.getRawPath())) throw invalid();
            } else {
                TenantIngressFormats.positiveLong(tenantId);
                if (!("/tenants/" + tenantId).equals(issuer.getRawPath())) throw invalid();
            }
            tokenRequest(scope);
        }
    }

    public record WorkbenchBO(String displayName, String version, String contractVersion,
            String compatibleHostRange, List<String> requiredCapabilities) {
        public WorkbenchBO {
            requiredCapabilities = requiredCapabilities == null ? List.of() : List.copyOf(requiredCapabilities);
        }

        private void validate() {
            if (!publicText(displayName, 120) || !metadataCode(version) || !metadataCode(contractVersion)
                    || !publicText(compatibleHostRange, 120)
                    || !compatibleHostRange.matches("[0-9A-Za-z.<>=~^|*+ -]{1,120}")
                    || requiredCapabilities.size() > 64
                    || requiredCapabilities.stream().anyMatch(capability -> !metadataCode(capability))
                    || requiredCapabilities.stream().distinct().count() != requiredCapabilities.size()) {
                throw invalid();
            }
        }
    }

    private static boolean secure(URI uri) {
        return uri != null && "https".equals(uri.getScheme()) && uri.getHost() != null
                && uri.getHost().equals(uri.getHost().toLowerCase(java.util.Locale.ROOT))
                && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                && uri.getPort() != 0 && uri.getPort() <= 65535 && uri.normalize().equals(uri)
                && uri.toASCIIString().length() <= 512;
    }

    private static boolean metadataCode(String value) {
        return value != null && value.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}");
    }

    private static boolean publicText(String value, int maximum) {
        return value != null && !value.isBlank() && value.equals(value.strip()) && value.length() <= maximum
                && value.chars().noneMatch(Character::isISOControl) && !value.contains("://");
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid tenant ingress provisioning configuration");
    }
}
