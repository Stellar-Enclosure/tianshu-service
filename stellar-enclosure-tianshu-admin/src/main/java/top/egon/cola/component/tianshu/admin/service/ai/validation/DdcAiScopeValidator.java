package top.egon.cola.component.tianshu.admin.service.ai.validation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.core.exception.CommonException;
import top.egon.cola.component.tianshu.admin.model.bo.DdcAiResourceBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceBO;
import top.egon.cola.component.tianshu.admin.repository.DdcAiResourceRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceEnvAppBindingRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceRepository;
import top.egon.cola.component.tianshu.admin.service.metadata.DdcScopeGate;
import top.egon.cola.component.tianshu.error.DdcErrorStatus;
import top.egon.cola.component.tianshu.model.ai.DdcAiScopeDTO;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;

import java.util.Objects;

@Slf4j
@Component("ddcAiScopeValidator")
@RequiredArgsConstructor
@Validated
public class DdcAiScopeValidator {

    @Qualifier("ddcScopeGate")
    private final DdcScopeGate scopeGate;

    @Qualifier("ddcAiResourceRepository")
    private final DdcAiResourceRepository resourceRepository;

    @Qualifier("ddcNamespaceRepository")
    private final DdcNamespaceRepository namespaceRepository;

    @Qualifier("ddcNamespaceEnvAppBindingRepository")
    private final DdcNamespaceEnvAppBindingRepository bindingRepository;

    private final top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionGuard permissionExecution;

    public Long resolveNamespaceIdForRead(@NotNull @Valid DdcAiScopeDTO scope) {
        return resolveNamespaceId(scope, Permission.READ);
    }

    /** Verifies catalog-level read capability for optional combinational list queries without requiring a single 4-part scope. */
    public void assertHasCatalogReadPermission() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            if (!authentication.isAuthenticated()
                    || !(authentication.getPrincipal() instanceof Rbac3UserDetails user)) {
                throw scopeForbidden();
            }
            if (authentication.getAuthorities().stream()
                    .noneMatch(authority -> "SCOPE_TIANSHU_AI_READ".equals(authority.getAuthority()))) {
                throw scopeForbidden();
            }
            user = permissionExecution.require(
                    top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionContext.currentApiKey());
            boolean allowed = user.permissions().contains("TIANSHU_AI_READ")
                    || user.permissions().contains("TIANSHU_AI_READ:*")
                    || user.permissions().stream().anyMatch(p -> p != null && p.startsWith("TIANSHU_AI_READ:"));
            if (!allowed) {
                throw scopeForbidden();
            }
            return;
        }
        if (DdcAiSystemActor.current().isPresent()) {
            if (MDC.get("tenantId") == null || MDC.get("tenantId").isBlank()) {
                throw scopeForbidden();
            }
            return;
        }
        throw scopeForbidden();
    }

    /** Resolves an optional namespace filter when both bizCode and namespaceCode are supplied; returns empty if absent. */
    public java.util.Optional<Long> findOptionalNamespaceIdForRead(String bizCode, String namespaceCode) {
        assertHasCatalogReadPermission();
        if (bizCode == null || bizCode.isBlank() || namespaceCode == null || namespaceCode.isBlank()) {
            return java.util.Optional.empty();
        }
        return namespaceRepository.findByBizCodeAndNamespaceCode(bizCode.trim(), namespaceCode.trim())
                .map(ns -> {
                    requireNamespacePermission(ns.getPublicId(), Permission.READ,
                            new DdcAiScopeDTO(bizCode.trim(), namespaceCode.trim(), "any", "any"));
                    return ns.getId();
                });
    }

    public Long resolveNamespaceIdForWrite(@NotNull @Valid DdcAiScopeDTO scope) {
        return resolveNamespaceId(scope, Permission.WRITE);
    }

    public Long resolveNamespaceIdForPublish(@NotNull @Valid DdcAiScopeDTO scope) {
        return resolveNamespaceId(scope, Permission.PUBLISH);
    }

    /** 下游使用上报的作用域解析；只读，不锁父级。 / Scope resolution for downstream usage reports; read-only, no parent locks. */
    public Long resolveNamespaceIdForReport(@NotNull @Valid DdcAiScopeDTO scope) {
        return resolveNamespaceId(scope, Permission.REPORT);
    }

    private Long resolveNamespaceId(DdcAiScopeDTO scope, Permission permission) {
        if (permission.locksParents()) {
            resourceRepository.lockScopeParentsForShare(scope);
            invalidateScopeCache(scope);
        }
        scopeGate.assertEnabled(scope.bizCode(), scope.appCode(), scope.env(), scope.namespaceCode());
        DdcNamespaceBO namespace = namespaceRepository.findByBizCodeAndNamespaceCode(
                        scope.bizCode(), scope.namespaceCode())
                .orElseThrow(() -> new CommonException(DdcErrorStatus.SCOPE_DISABLED));
        boolean bound = bindingRepository.findAll(scope.bizCode(), scope.namespaceCode(), scope.env(), scope.appCode())
                .stream().anyMatch(binding -> Boolean.TRUE.equals(binding.getEnabled()));
        if (!bound) throw new CommonException(DdcErrorStatus.SCOPE_DISABLED);
        requireNamespacePermission(namespace.getPublicId(), permission, scope);
        return namespace.getId();
    }

    private void invalidateScopeCache(DdcAiScopeDTO scope) {
        scopeGate.invalidate("biz:" + scope.bizCode());
        scopeGate.invalidate("namespace:" + scope.bizCode() + ":" + scope.namespaceCode());
        scopeGate.invalidate("env:" + scope.env());
        scopeGate.invalidate("app:" + scope.bizCode() + ":" + scope.appCode());
    }

    public void assertCanRead(@NotNull @Valid DdcAiResourceBO resource) {
        assertResourceScope(resource, Permission.READ);
    }

    public void assertCanWrite(@NotNull @Valid DdcAiResourceBO resource) {
        assertResourceScope(resource, Permission.WRITE);
    }

    public void assertCanPublish(@NotNull @Valid DdcAiResourceBO resource) {
        assertResourceScope(resource, Permission.PUBLISH);
    }

    public void assertCanReport(@NotNull @Valid DdcAiResourceBO resource) {
        assertResourceScope(resource, Permission.REPORT);
    }

    private void assertResourceScope(DdcAiResourceBO resource, Permission permission) {
        String namespaceCode = resource.getNamespaceCode();
        if (namespaceCode == null) {
            DdcNamespaceBO namespace = namespaceRepository.findActiveById(resource.getNamespaceId())
                    .filter(row -> Objects.equals(row.getBizCode(), resource.getBizCode()))
                    .orElseThrow(() -> new CommonException(DdcErrorStatus.SCOPE_DISABLED));
            namespaceCode = namespace.getNamespaceCode();
        }
        Long resolvedNamespaceId = resolveNamespaceId(new DdcAiScopeDTO(resource.getBizCode(),
                namespaceCode, resource.getEnvCode(), resource.getAppCode()), permission);
        if (!resolvedNamespaceId.equals(resource.getNamespaceId())) {
            throw new CommonException(DdcErrorStatus.SCOPE_DISABLED);
        }
    }

    private void requireNamespacePermission(
            String namespacePublicId,
            Permission permission,
            DdcAiScopeDTO scope) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal()
                instanceof top.egon.cola.platform.tianquan.shoubing.contract.ServiceIdentityPrincipal) {
            try {
                top.egon.cola.component.tianshu.admin.security.ai.DdcAiServiceCallerResolver.current(
                        top.egon.cola.component.tianshu.api.ai.DdcAiHttpContract.Operation.valueOf(permission.name()), scope);
                return;
            } catch (top.egon.cola.component.tianshu.admin.security.ai.DdcAiServiceCallerResolver.Rejected denied) {
                throw scopeForbidden();
            }
        }
        if (authentication != null) {
            if (permission == Permission.REPORT) {
                throw scopeForbidden();
            }
            if (!authentication.isAuthenticated()
                    || !(authentication.getPrincipal() instanceof Rbac3UserDetails user)) {
                throw scopeForbidden();
            }
            String basePermission = "TIANSHU_AI_" + permission.name();
            String oauthScope = permission == Permission.READ ? "TIANSHU_AI_READ" : "TIANSHU_AI_WRITE";
            if (authentication.getAuthorities().stream().noneMatch(authority -> ("SCOPE_" + oauthScope).equals(authority.getAuthority()))) {
                throw scopeForbidden();
            }
            user = permissionExecution.require(top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionContext.currentApiKey());
            if (!user.permissions().contains(basePermission)
                    && !user.permissions().contains(basePermission + ":*")
                    && !user.permissions().contains(basePermission + ":" + namespacePublicId)) {
                throw scopeForbidden();
            }
            return;
        }

        if (DdcAiSystemActor.current().isPresent()) {
            if (MDC.get("tenantId") == null || MDC.get("tenantId").isBlank()) {
                throw scopeForbidden();
            }
            return;
        }

        throw scopeForbidden();
    }

    private static CommonException scopeForbidden() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getDetails()
                instanceof top.egon.cola.platform.tianquan.shoubing.starter.security.domain.TokenAuditProofBO) {
            var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            boolean delivered = attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet
                    && top.egon.cola.platform.tianquan.shoubing.starter.security.IdpSecurityObservationFilter.authorizationObservationContext(servlet.getRequest()) != null
                    && top.egon.cola.platform.tianquan.shoubing.starter.security.IdpSecurityObservationFilter.beforeAuthorizationDenied(servlet.getRequest());
            if (!delivered) {
                // Existing AI advice maps this dependency category to 503 with its unchanged ResultRecord shape.
                return new CommonException(56310, "OAUTH_AUDIT_DELIVERY_UNAVAILABLE", "OAuth authorization audit is unavailable");
            }
        }
        return new CommonException(56307, "TIANSHU_AI_SCOPE_FORBIDDEN",
                "AI permission is required for the requested namespace");
    }

    private enum Permission {
        READ(false),
        WRITE(true),
        PUBLISH(true),
        REPORT(false);

        private final boolean locksParents;

        Permission(boolean locksParents) {
            this.locksParents = locksParents;
        }

        boolean locksParents() {
            return locksParents;
        }
    }
}
