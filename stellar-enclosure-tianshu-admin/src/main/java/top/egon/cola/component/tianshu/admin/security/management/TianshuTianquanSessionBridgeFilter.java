package top.egon.cola.component.tianshu.admin.security.management;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingActor;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingActorResolver;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingException;
import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerificationException;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanVerifiedJwtVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.ActiveRoleDescriptor;
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.RuntimePolicyBinding;
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.SystemAuthorizationSnapshot;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.CatalogScope;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.EffectivePermissionSnapshot;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ManifestDigests;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionPolicyRegistry;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;
import top.egon.cola.platform.tianquan.shoubing.contract.AuthenticationContext;
import top.egon.cola.platform.tianquan.shoubing.contract.IdentityPrincipal;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bridges verified Tianquan opaque session tokens (e.g. {@code tq_...}) into Tianshu's
 * {@link Rbac3UserDetails} security context so authenticated Tianquan users can access
 * all Tianshu admin APIs while leaving legacy OAuth2 JWT requests untouched.
 */
@Slf4j
public class TianshuTianquanSessionBridgeFilter extends OncePerRequestFilter {

    public static final String TOKEN_ID_PREFIX = "tq-session-";
    private static final java.util.concurrent.ConcurrentHashMap<String, SystemAuthorizationSnapshot> ACTIVE_BRIDGED_SNAPSHOTS =
            new java.util.concurrent.ConcurrentHashMap<>();

    public static SystemAuthorizationSnapshot getBridgedSnapshot(String tokenId) {
        return tokenId == null ? null : ACTIVE_BRIDGED_SNAPSHOTS.get(tokenId);
    }

    private static final Set<String> TIANSHU_PERMISSIONS = Set.of(
            DdcPermissionCodes.READ,
            DdcPermissionCodes.WRITE,
            DdcPermissionCodes.PUBLISH,
            DdcPermissionCodes.CACHE,
            DdcPermissionCodes.OPERATION_LOG_READ,
            DdcPermissionCodes.OPERATION_LOG_DETAIL,
            DdcPermissionCodes.I18N_READ,
            DdcPermissionCodes.AI_READ,
            DdcPermissionCodes.AI_WRITE,
            DdcPermissionCodes.AI_PUBLISH,
            DdcPermissionCodes.AI_REPORT,
            DdcPermissionCodes.NAMESPACE_TEMPLATE_SYSTEM,
            DdcPermissionCodes.NAMESPACE_TEMPLATE_PERSONAL,
            DdcPermissionCodes.NAMESPACE_EXPORT,
            DdcPermissionCodes.SI_RESOURCE_READ,
            DdcPermissionCodes.SI_RESOURCE_WRITE,
            DdcPermissionCodes.SI_RESOURCE_PUBLISH,
            DdcPermissionCodes.SI_RESOURCE_PROMOTE,
            DdcPermissionCodes.SI_RESOURCE_ARCHIVE,
            DdcPermissionCodes.SI_BINDING_WRITE,
            DdcPermissionCodes.SI_INDEX_MANAGE
    );

    private static final List<String> SCOPE_AUTHORITIES = List.of(
            "SCOPE_TIANSHU_READ",
            "SCOPE_TIANSHU_I18N_READ",
            "SCOPE_TIANSHU_WRITE",
            "SCOPE_TIANSHU_PUBLISH",
            "SCOPE_TIANSHU_CACHE",
            "SCOPE_TIANSHU_AI_READ",
            "SCOPE_TIANSHU_AI_WRITE",
            "SCOPE_TIANSHU_AI_PUBLISH",
            "SCOPE_TIANSHU_OPERATION_LOG_READ",
            "SCOPE_TIANSHU_OPERATION_LOG_DETAIL",
            "SCOPE_TIANSHU_SI_READ",
            "SCOPE_TIANSHU_SI_WRITE",
            "SCOPE_TIANSHU_SI_PUBLISH",
            "SCOPE_TIANSHU_SI_PROMOTE",
            "SCOPE_TIANSHU_SI_ARCHIVE",
            "SCOPE_TIANSHU_SI_BINDING_WRITE",
            "SCOPE_TIANSHU_SI_INDEX_MANAGE",
            "SCOPE_TIANSHU_ALL"
    );

    private static final String DATA_SCOPE_APP_CODES = "tianshu,tianxuan";

    private final TianshuModelingActorResolver actorResolver;
    private final RegistryMetadata registryMetadata;
    private final TianquanJwtVerifier jwtVerifier;
    private final ObjectProvider<TianquanDataScopeProvider> dataScopeProviderObjectProvider;
    private final TianquanDataScopeProvider directDataScopeProvider;
    private final ObjectProvider<TianquanAuthProperties> authPropertiesObjectProvider;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public TianshuTianquanSessionBridgeFilter(
            TianshuModelingActorResolver actorResolver,
            PermissionPolicyRegistry policyRegistry) {
        this(actorResolver, policyRegistry, null, null, null, null);
    }

    public TianshuTianquanSessionBridgeFilter(
            TianshuModelingActorResolver actorResolver,
            PermissionPolicyRegistry policyRegistry,
            TianquanJwtVerifier jwtVerifier) {
        this(actorResolver, policyRegistry, jwtVerifier, null, null, null);
    }

    public TianshuTianquanSessionBridgeFilter(
            TianshuModelingActorResolver actorResolver,
            PermissionPolicyRegistry policyRegistry,
            TianquanJwtVerifier jwtVerifier,
            ObjectProvider<TianquanDataScopeProvider> dataScopeProvider) {
        this(actorResolver, policyRegistry, jwtVerifier, dataScopeProvider, null, null);
    }

    public TianshuTianquanSessionBridgeFilter(
            TianshuModelingActorResolver actorResolver,
            PermissionPolicyRegistry policyRegistry,
            TianquanJwtVerifier jwtVerifier,
            ObjectProvider<TianquanDataScopeProvider> dataScopeProvider,
            ObjectProvider<TianquanAuthProperties> authPropertiesProvider) {
        this(actorResolver, policyRegistry, jwtVerifier, dataScopeProvider, null, authPropertiesProvider);
    }

    public TianshuTianquanSessionBridgeFilter(
            TianshuModelingActorResolver actorResolver,
            PermissionPolicyRegistry policyRegistry,
            TianquanJwtVerifier jwtVerifier,
            TianquanDataScopeProvider directDataScopeProvider) {
        this(actorResolver, policyRegistry, jwtVerifier, null, directDataScopeProvider, null);
    }

    private TianshuTianquanSessionBridgeFilter(
            TianshuModelingActorResolver actorResolver,
            PermissionPolicyRegistry policyRegistry,
            TianquanJwtVerifier jwtVerifier,
            ObjectProvider<TianquanDataScopeProvider> dataScopeProviderObjectProvider,
            TianquanDataScopeProvider directDataScopeProvider,
            ObjectProvider<TianquanAuthProperties> authPropertiesObjectProvider) {
        this.actorResolver = actorResolver;
        this.registryMetadata = RegistryMetadata.extract(policyRegistry);
        this.jwtVerifier = jwtVerifier;
        this.dataScopeProviderObjectProvider = dataScopeProviderObjectProvider;
        this.directDataScopeProvider = directDataScopeProvider;
        this.authPropertiesObjectProvider = authPropertiesObjectProvider;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/api/v1/")) {
            return true;
        }
        if (path.startsWith("/api/v1/tianshu/modeling/")
                || "/api/v1/tianshu/i18n/public/bundle".equals(path)) {
            return true;
        }
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return true;
        }
        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            return true;
        }
        if (token.indexOf('.') < 0) {
            return false;
        }
        return jwtVerifier == null || !jwtVerifier.isTianquanJwt(token);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String rawBearer = request.getHeader(HttpHeaders.AUTHORIZATION).substring(7).trim();
        VerifiedBridgeActor verifiedActor;
        try {
            if (jwtVerifier != null && jwtVerifier.isTianquanJwt(rawBearer)) {
                verifiedActor = verifyTianquanJwtLocally(rawBearer, request);
            } else {
                TianshuModelingActor resolved = actorResolver.requireActor(request);
                TianquanMeDataScopeVO dataScope = loadUserDataScope(rawBearer);
                verifiedActor = new VerifiedBridgeActor(resolved, dataScope);
            }
        } catch (TianshuModelingException ex) {
            writeError(response, ex.getStatus().value(), ex.getMessage());
            return;
        }
        TianshuModelingActor actor = verifiedActor.actor();
        TianquanMeDataScopeVO meDataScope = verifiedActor.dataScope();

        if (!actor.hasApp("tianshu") && !actor.hasApp("tianxuan")) {
            writeError(response, 403, "当前租户未开通天枢或天璇应用权限");
            return;
        }

        String tenantId = Long.toString(actor.tenantId());
        String subject = actor.username() != null && !actor.username().isBlank()
                ? actor.username().trim()
                : (actor.userId() != null ? "user-" + actor.userId() : "tianquan-user");
        String roleCode = actor.superAdmin() ? "SYSTEM_SUPER_ADMIN" : "TENANT_TIANSHU_USER";
        String roleId = actor.superAdmin() ? "1" : "2";
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(3600);

        String tokenId = TOKEN_ID_PREFIX + tenantId + "-" + java.util.UUID.randomUUID();
        IdentityPrincipal identity = new IdentityPrincipal(
                subject,
                tenantId,
                tokenId,
                Set.of("tianshu"),
                now,
                expiresAt,
                AuthenticationContext.password()
        );

        CatalogScope catalogScope = registryMetadata.resolveScope(tenantId);
        EffectivePermissionSnapshot permissionSnapshot = new EffectivePermissionSnapshot(
                "https://tianquan.stellar.internal/tenants/" + tenantId,
                subject,
                catalogScope,
                "1",
                "1",
                "1",
                new EffectivePermissionSnapshot.ActiveRoleContext("tianshu", List.of(roleId), List.of(roleId)),
                List.copyOf(TIANSHU_PERMISSIONS),
                expiresAt
        );
        SystemAuthorizationSnapshot snapshot = new SystemAuthorizationSnapshot(
                tenantId,
                subject,
                actor.userId() != null ? Long.toString(actor.userId()) : subject,
                "tianshu",
                1L,
                1L,
                List.of(roleId),
                List.of(new ActiveRoleDescriptor(roleId, roleCode, "tianshu")),
                null,
                TIANSHU_PERMISSIONS,
                registryMetadata.resourceCodes(),
                Map.of(),
                Map.of(),
                "tianquan-session-bridge",
                now,
                expiresAt,
                permissionSnapshot,
                registryMetadata.policyBinding()
        );
        Rbac3UserDetails userDetails = new Rbac3UserDetails(identity, snapshot);
        LinkedHashSet<GrantedAuthority> authorities = new LinkedHashSet<>(userDetails.getAuthorities());
        for (String scopeAuthority : SCOPE_AUTHORITIES) {
            authorities.add(new SimpleGrantedAuthority(scopeAuthority));
        }
        UsernamePasswordAuthenticationToken auth =
                UsernamePasswordAuthenticationToken.authenticated(userDetails, null, authorities);
        SecurityContextHolder.getContext().setAuthentication(auth);

        // Hide Authorization header from downstream legacy IdpBearerAuthenticationFilter so it
        // does not reject the opaque Tianquan token as JWT_INVALID, while exposing the verified
        // bearer token via VerifiedUserTokenCarrier for AuthorizationSnapshotLoader.requireProof().
        HttpServletRequest sanitized = new AuthorizationStrippedRequestWrapper(request);
        top.egon.cola.platform.tianquan.shoubing.starter.security.VerifiedUserTokenCarrier.set(sanitized, rawBearer);
        ACTIVE_BRIDGED_SNAPSHOTS.put(tokenId, snapshot);
        try (TianquanDataScopeContext.ScopeToken ignored =
                     meDataScope != null ? TianquanDataScopeContext.openActor(meDataScope) : null) {
            filterChain.doFilter(sanitized, response);
        } finally {
            ACTIVE_BRIDGED_SNAPSHOTS.remove(tokenId);
            top.egon.cola.platform.tianquan.shoubing.starter.security.VerifiedUserTokenCarrier.clear(sanitized);
        }
    }

    private VerifiedBridgeActor verifyTianquanJwtLocally(String rawToken, HttpServletRequest request) {
        final TianquanVerifiedJwtVO verified;
        try {
            verified = jwtVerifier.verifyAccessToken(rawToken);
        } catch (TianquanJwtVerificationException ex) {
            throw TianshuModelingException.unauthorized(ex.getMessage());
        }
        if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.USER_ACCESS) {
            String headerTenantId = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID);
            if (headerTenantId != null && !headerTenantId.isBlank()
                    && !headerTenantId.trim().equals(String.valueOf(verified.tenantId()))) {
                throw TianshuModelingException.forbidden("请求头租户与当前登录令牌租户不匹配");
            }
            TianshuModelingActor actor = new TianshuModelingActor(
                    verified.tenantId(),
                    verified.tenantCode() == null ? "" : verified.tenantCode(),
                    verified.superAdmin(),
                    verified.userId(),
                    verified.username() == null ? "" : verified.username(),
                    Set.of("tianshu")
            );
            return new VerifiedBridgeActor(actor, loadUserDataScope(rawToken));
        }
        if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS) {
            if (!verified.audience().contains("tianshu") && !verified.audience().contains("stellar-internal")) {
                throw TianshuModelingException.forbidden("服务客户端令牌未获授访问天枢配置资源 (audience=tianshu)");
            }
            long tenantId = 1L;
            String headerTenantId = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID);
            if (headerTenantId != null && !headerTenantId.isBlank()) {
                try {
                    tenantId = Long.parseLong(headerTenantId.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            String tenantCode = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_CODE);
            Long actingUserId = null;
            String actingHeader = request.getHeader(TianquanClientCredentialsClient.HEADER_ACTING_USER_ID);
            if (actingHeader != null && !actingHeader.isBlank()) {
                try {
                    actingUserId = Long.parseLong(actingHeader.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            String cleanTenantCode = tenantCode == null ? "" : tenantCode.trim();
            TianshuModelingActor actor = new TianshuModelingActor(
                    tenantId,
                    cleanTenantCode,
                    true,
                    actingUserId,
                    "client:" + verified.clientId(),
                    Set.of("tianshu")
            );
            TianquanMeDataScopeVO serviceScope =
                    TianquanMeDataScopeVO.serviceAll(tenantId, cleanTenantCode, verified.clientId());
            return new VerifiedBridgeActor(actor, serviceScope);
        }
        throw TianshuModelingException.unauthorized("不支持的天权令牌类型");
    }

    private TianquanMeDataScopeVO loadUserDataScope(String rawBearer) {
        TianquanDataScopeProvider provider = directDataScopeProvider != null
                ? directDataScopeProvider
                : (dataScopeProviderObjectProvider != null ? dataScopeProviderObjectProvider.getIfAvailable() : null);
        if (provider == null) {
            return null;
        }
        try {
            return provider.load(rawBearer, DATA_SCOPE_APP_CODES).orElse(null);
        } catch (RuntimeException ex) {
            TianquanAuthProperties props = authPropertiesObjectProvider != null
                    ? authPropertiesObjectProvider.getIfAvailable()
                    : null;
            boolean failClosed = props == null || props.getDataScope().isFailClosed();
            if (failClosed) {
                log.warn("Failed to load Tianquan DataScope snapshot (failClosed=true): {}", ex.getMessage());
                throw TianshuModelingException.forbidden("无法获取天权数据权限快照");
            }
            log.warn("Failed to load Tianquan DataScope snapshot (failClosed=false): {}", ex.getMessage());
            return null;
        }
    }

    private record VerifiedBridgeActor(TianshuModelingActor actor, TianquanMeDataScopeVO dataScope) {
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("code", status);
        body.put("message", message);
        body.put("data", null);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    private record RegistryMetadata(
            List<CatalogScope> expectedScopes,
            RuntimePolicyBinding policyBinding,
            Set<String> resourceCodes
    ) {
        CatalogScope resolveScope(String tenantId) {
            if (!expectedScopes.isEmpty()) {
                for (CatalogScope scope : expectedScopes) {
                    if (tenantId.equals(scope.tenantId())) {
                        return scope;
                    }
                }
                CatalogScope template = expectedScopes.getFirst();
                return new CatalogScope(
                        template.catalogScopeId(),
                        tenantId,
                        template.businessCode(),
                        template.applicationCode(),
                        template.namespaceCode(),
                        template.environment());
            }
            return new CatalogScope("1", tenantId, "xingyuan", "tianshu", "default", "test");
        }

        @SuppressWarnings("unchecked")
        static RegistryMetadata extract(PermissionPolicyRegistry registry) {
            if (registry == null) {
                return new RegistryMetadata(List.of(), null, Set.of());
            }
            try {
                PermissionManifest manifest = (PermissionManifest) readField(registry, "manifest");
                ManifestDigests digests = (ManifestDigests) readField(registry, "digests");
                String artifactDigest = (String) readField(registry, "artifactDigest");
                Map<String, ?> resources = (Map<String, ?>) readField(registry, "resources");
                List<CatalogScope> scopes = (List<CatalogScope>) readField(registry, "expectedScopes");
                String safeArtifactDigest = artifactDigest != null && artifactDigest.matches("[0-9a-f]{64}")
                        ? artifactDigest
                        : "0".repeat(64);
                RuntimePolicyBinding binding = manifest != null && digests != null && artifactDigest != null
                        ? new RuntimePolicyBinding(
                                manifest.producer().id(),
                                "1",
                                safeArtifactDigest,
                                digests.policyDigest(),
                                digests.manifestDigest())
                        : new RuntimePolicyBinding(
                                "tianshu-java",
                                "1",
                                safeArtifactDigest,
                                safeArtifactDigest,
                                safeArtifactDigest);
                Set<String> keys = resources == null ? Set.of() : Set.copyOf(resources.keySet());
                List<CatalogScope> safeScopes = scopes == null ? List.of() : List.copyOf(scopes);
                log.info("Initialized Tianquan session bridge metadata: scopes={}, resources={}, bindingPresent={}",
                        safeScopes.size(), keys.size(), binding != null);
                return new RegistryMetadata(safeScopes, binding, keys);
            } catch (Exception ex) {
                log.warn("Failed to extract PermissionPolicyRegistry metadata for Tianquan session bridge: {}", ex.getMessage());
                return new RegistryMetadata(List.of(), null, Set.of());
            }
        }

        private static Object readField(Object target, String name) throws Exception {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        }
    }

    private static final class AuthorizationStrippedRequestWrapper extends HttpServletRequestWrapper {
        AuthorizationStrippedRequestWrapper(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getHeader(String name) {
            if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)) {
                return null;
            }
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)) {
                return Collections.emptyEnumeration();
            }
            return super.getHeaders(name);
        }
    }
}
