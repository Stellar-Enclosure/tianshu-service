package top.egon.cola.component.tianshu.admin.service.i18n;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import top.egon.cola.component.common.core.exception.CommonException;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.component.tianshu.admin.model.dto.DdcI18nScope;
import top.egon.cola.component.tianshu.admin.repository.DdcI18nPageRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceEnvAppBindingRepository;
import top.egon.cola.component.tianshu.admin.security.management.DdcAdminCapability;
import top.egon.cola.component.tianshu.admin.service.metadata.DdcScopeGate;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;

@Component("ddcI18nScopeValidator")
@RequiredArgsConstructor
public class DdcI18nScopeValidator {
    @Qualifier("ddcScopeGate") private final DdcScopeGate scopeGate;
    @Qualifier("ddcI18nPageRepository") private final DdcI18nPageRepository repository;
    @Qualifier("ddcNamespaceEnvAppBindingRepository") private final DdcNamespaceEnvAppBindingRepository bindings;

    private final top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionGuard permissionExecution;

    public Long require(DdcI18nScope scope, DdcAdminCapability capability) {
        return require(scope, capability, true);
    }

    /** Caller has fenced the matching metadata scope in the same transaction. */
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    Long requireWithMetadataFence(DdcI18nScope scope, DdcAdminCapability capability) {
        return require(scope, capability, false);
    }

    private Long require(DdcI18nScope scope, DdcAdminCapability capability, boolean acquireParentLocks) {
        requirePermission(capability);
        return requireEnabledScope(scope, acquireParentLocks
                && (capability == DdcAdminCapability.WRITE || capability == DdcAdminCapability.PUBLISH));
    }

    boolean availableForAdminBootstrap(DdcI18nScope scope) {
        requirePermission(DdcAdminCapability.READ);
        try {
            requireEnabledScope(scope, false);
            return true;
        } catch (CommonException unavailable) {
            // Keep the console available to administrators while its metadata is being repaired.
            if (unavailable.getCode() == 56406 || unavailable.getCode() == 56042) return false;
            throw unavailable;
        }
    }

    private Long requireEnabledScope(DdcI18nScope scope, boolean acquireParentLocks) {
        validateScope(scope);
        if (acquireParentLocks && org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            repository.lockScope(scope);
        }
        var namespace = scopeGate.requireEnabledNamespaceFresh(scope.bizCode(), scope.appCode(), scope.env(), scope.namespaceCode());
        if (bindings.findAll(scope.bizCode(), scope.namespaceCode(), scope.env(), scope.appCode()).stream()
                .noneMatch(binding -> Boolean.TRUE.equals(binding.getEnabled()))) throw missingScope();
        return namespace.getId();
    }

    public void requirePermission(DdcAdminCapability capability) {
        permissionExecution.require(top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionContext.currentApiKey());
        if (!hasPermission(capability)) {
            throw new CommonException(56407, "TIANSHU_I18N_SCOPE_FORBIDDEN", "Page language permission is required");
        }
        EgonColaTenantIdProvider.currentTenantId();
    }

    public boolean hasPermission(DdcAdminCapability capability) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof Rbac3UserDetails
                && (authorized(authentication, capability) || capability == DdcAdminCapability.I18N_READ
                && authorized(authentication, DdcAdminCapability.READ));
    }

    private boolean authorized(Authentication authentication, DdcAdminCapability capability) {
        return authentication.getAuthorities().stream().anyMatch(a -> ("SCOPE_TIANSHU_" + capability.name()).equals(a.getAuthority()))
                && authentication.getPrincipal() instanceof Rbac3UserDetails user
                && user.hasPermission(capability.value());
    }

    private void validateScope(DdcI18nScope scope) {
        if (scope == null) throw DdcI18nValidation.invalid("Scope is required");
        check(scope.bizCode(), 128);
        check(scope.namespaceCode(), 128);
        check(scope.env(), 32);
        check(scope.appCode(), 128);
    }

    private void check(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max || value.chars().anyMatch(Character::isISOControl)) {
            throw DdcI18nValidation.invalid("Invalid scope");
        }
    }

    private static CommonException missingScope() {
        return new CommonException(56406, "TIANSHU_I18N_SCOPE_NOT_FOUND", "Page language scope is unavailable");
    }
}
