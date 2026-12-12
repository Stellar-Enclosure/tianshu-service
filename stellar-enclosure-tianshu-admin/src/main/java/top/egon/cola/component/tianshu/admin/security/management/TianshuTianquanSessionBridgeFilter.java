package top.egon.cola.component.tianshu.admin.security.management;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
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
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.SystemAuthorizationSnapshot;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;
import top.egon.cola.platform.tianquan.shoubing.contract.AuthenticationContext;
import top.egon.cola.platform.tianquan.shoubing.contract.IdentityPrincipal;

import java.io.IOException;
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
            "SCOPE_TIANSHU_ALL"
    );

    private final TianshuModelingActorResolver actorResolver;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public TianshuTianquanSessionBridgeFilter(TianshuModelingActorResolver actorResolver) {
        this.actorResolver = actorResolver;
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
        // Only bridge opaque Tianquan session tokens (not 3-segment OAuth2 JWTs).
        return token.isEmpty() || token.indexOf('.') >= 0;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        TianshuModelingActor actor;
        try {
            actor = actorResolver.requireActor(request);
        } catch (TianshuModelingException ex) {
            writeError(response, ex.getStatus().value(), ex.getMessage());
            return;
        }

        if (!actor.hasApp("tianshu")) {
            writeError(response, 403, "当前租户未开通天枢应用权限");
            return;
        }

        String tenantId = Long.toString(actor.tenantId());
        String subject = actor.username() != null && !actor.username().isBlank()
                ? actor.username().trim()
                : (actor.userId() != null ? "user-" + actor.userId() : "tianquan-user");
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(3600);

        IdentityPrincipal identity = new IdentityPrincipal(
                subject,
                tenantId,
                "tq-session-" + tenantId + "-" + subject,
                Set.of("tianshu"),
                now,
                expiresAt,
                AuthenticationContext.password()
        );
        SystemAuthorizationSnapshot snapshot = new SystemAuthorizationSnapshot(
                tenantId,
                subject,
                actor.userId() != null ? Long.toString(actor.userId()) : subject,
                "tianshu",
                1L,
                1L,
                List.of(actor.superAdmin() ? "SYSTEM_SUPER_ADMIN" : "TENANT_TIANSHU_USER"),
                TIANSHU_PERMISSIONS,
                Map.of(),
                Map.of(),
                "tianquan-session-bridge",
                now,
                expiresAt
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
        // does not reject the opaque Tianquan token as JWT_INVALID.
        HttpServletRequest sanitized = new AuthorizationStrippedRequestWrapper(request);
        filterChain.doFilter(sanitized, response);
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
