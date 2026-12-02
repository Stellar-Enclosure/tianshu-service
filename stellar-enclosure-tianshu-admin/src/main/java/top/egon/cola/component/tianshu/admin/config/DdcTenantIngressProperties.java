package top.egon.cola.component.tianshu.admin.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceIdentityPrincipal;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceTokenContext;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpAuthenticationToken;
import top.egon.cola.platform.tianquan.shoubing.starter.security.domain.TokenAuditProofBO;

import java.net.URI;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Validated
@ConfigurationProperties("egon.cola.component.tianshu.tenant-ingress")
public record DdcTenantIngressProperties(
        @NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,31}") String environment,
        Map<@NotBlank String, @Valid CallerBindingDTO> callers,
        @NotNull @Positive @DefaultValue(DdcTenantIngressProperties.CONTROL_OWNER) Long controlOwnerIdentityTenantId,
        Map<@NotBlank String, @Valid CallerBindingDTO> publisherCallers) {
    public static final String ON = "egon.cola.platform.tianquan.shoubing.tenant-ingress.enabled";
    public static final String CONTROL_OWNER = "119667689788309504";
    public static final String SNAPSHOT_SCOPE = "service:tenant-ingress:snapshot";
    public static final String ROUTE_READ_SCOPE = "service:tenant-ingress:route-read";
    public static final String ROUTE_REPORT_SCOPE = "service:tenant-ingress:route-report";
    public static final Set<String> LOCAL_APPS = Set.of("portal", "tianquan-jianshen", "yuheng", "tianshu", "tianquan-shoubing");

    @ConstructorBinding
    public DdcTenantIngressProperties {
        callers = callers == null ? Map.of() : Map.copyOf(callers);
        publisherCallers = publisherCallers == null ? Map.of() : Map.copyOf(publisherCallers);
        if (publisherCallers.values().stream().anyMatch(binding -> !binding.apps().equals(LOCAL_APPS))) {
            throw new IllegalArgumentException("TIANSHU_TENANT_INGRESS_PUBLISHER_BINDING_INVALID");
        }
    }

    public DdcTenantIngressProperties(String environment, Map<String, CallerBindingDTO> callers) {
        this(environment, callers, Long.valueOf(CONTROL_OWNER), Map.of());
    }

    public DdcTenantIngressProperties(String environment, Map<String, CallerBindingDTO> callers,
                                      Long controlOwnerIdentityTenantId) {
        this(environment, callers, controlOwnerIdentityTenantId, Map.of());
    }

    public Optional<CallerBindingDTO> authorizedCaller(IdpAuthenticationToken token) {
        return verifiedPrincipal(token, SNAPSHOT_SCOPE).flatMap(principal -> Optional.ofNullable(callers.get(principal.clientId()))
                .filter(binding -> binding.matches(token, principal)));
    }

    public Optional<String> authorizedPublisher(IdpAuthenticationToken token, String scope) {
        if (!ROUTE_READ_SCOPE.equals(scope) && !ROUTE_REPORT_SCOPE.equals(scope)) return Optional.empty();
        return verifiedPrincipal(token, scope).filter(principal -> {
            var binding = publisherCallers.get(principal.clientId());
            return binding != null && binding.matches(token, principal);
        }).map(ServiceIdentityPrincipal::clientId);
    }

    private Optional<ServiceIdentityPrincipal> verifiedPrincipal(IdpAuthenticationToken token, String scope) {
        if (!(token.getPrincipal() instanceof ServiceIdentityPrincipal principal)
                || principal.scopeContext() != ServiceTokenContext.TENANT
                || !controlOwnerIdentityTenantId.toString().equals(principal.tenantId()) || principal.resourceVersion() <= 0
                || !principal.scopes().contains(scope) || !environment.equals(principal.sourceEnvironment())
                || token.getAuthorities().stream().noneMatch(authority -> ("SCOPE_" + scope).equals(authority.getAuthority()))) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }

    public record CallerBindingDTO(@NotNull URI issuer, @NotNull URI resourceUri, @NotBlank String appId,
                                   @NotBlank String sourceBizCode, @NotBlank String sourceAppCode,
                                   @NotEmpty Set<String> apps) {
        public CallerBindingDTO {
            if (!https(issuer) || !https(resourceUri) || apps == null || !LOCAL_APPS.containsAll(apps)) {
                throw new IllegalArgumentException("TIANSHU_TENANT_INGRESS_CALLER_BINDING_INVALID");
            }
            apps = Set.copyOf(apps);
        }

        boolean matches(IdpAuthenticationToken token, ServiceIdentityPrincipal principal) {
            if (!(token.getDetails() instanceof TokenAuditProofBO proof)
                    || !exact(issuer, proof.issuer()) || !exact(resourceUri, proof.resource())) {
                return false;
            }
            try {
                return exact(issuer, token.verifiedIssuer()) && exact(resourceUri, principal.resourceUri())
                        && appId.equals(principal.appId()) && sourceBizCode.equals(principal.sourceBizCode())
                        && sourceAppCode.equals(principal.sourceAppCode());
            } catch (IllegalStateException missingIssuer) {
                return false;
            }
        }

        private static boolean exact(URI expected, URI observed) {
            return observed != null && expected.toASCIIString().equals(observed.toASCIIString());
        }

        private static boolean https(URI uri) {
            return uri != null && "https".equals(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null;
        }
    }
}
