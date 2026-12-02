package top.egon.cola.component.tianshu.admin.service.ingress;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.bo.DdcAppBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceEnvAppBindingBO;
import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.component.tianshu.admin.repository.DdcAppRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcBizRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcEnvRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceEnvAppBindingRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceRepository;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.APP_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.BIZ_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.ENV;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.NAMESPACE_CODE;

/** Creates the fixed visibility metadata inside the first reserved draft transaction. */
@Slf4j
@Service("ddcTenantIngressScopeInitializer")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressScopeInitializer {

    private final DdcTenantIngressAccessPolicy access;
    @Qualifier("ddcBizRepository") private final DdcBizRepository businesses;
    @Qualifier("ddcEnvRepository") private final DdcEnvRepository environments;
    @Qualifier("ddcAppRepository") private final DdcAppRepository apps;
    @Qualifier("ddcNamespaceRepository") private final DdcNamespaceRepository namespaces;
    @Qualifier("ddcNamespaceEnvAppBindingRepository") private final DdcNamespaceEnvAppBindingRepository bindings;
    @Qualifier("ddcPublishClock") private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public void initialize() {
        long owner = access.requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_WRITE).tenantId();
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new DdcTenantIngressException(503, "TENANT_INGRESS_WRITE_TRANSACTION_REQUIRED");
        }
        var business = businesses.findByBizCode(BIZ_CODE).orElseThrow(DdcTenantIngressScopeInitializer::invalidScope);
        var environment = environments.findByEnvCode(ENV).orElseThrow(DdcTenantIngressScopeInitializer::invalidScope);
        if (!active(owner, business.getTenantId(), business.getId(), business.getEnabled(), business.getDeletedAt())
                || !BIZ_CODE.equals(business.getBizCode())
                || !active(owner, environment.getTenantId(), environment.getId(), environment.getEnabled(), environment.getDeletedAt())
                || !ENV.equals(environment.getEnvCode())) {
            throw invalidScope();
        }

        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        var app = apps.findByBizCodeAndAppCode(BIZ_CODE, APP_CODE).orElseGet(() -> {
            if (apps.existsByAppCode(APP_CODE)) throw invalidScope();
            return apps.insert(DdcAppBO.builder().tenantId(owner).bizCode(BIZ_CODE).appCode(APP_CODE).appName(APP_CODE)
                    .enabled(true).createdAt(now).updatedAt(now).build());
        });
        if (!active(owner, app.getTenantId(), app.getId(), app.getEnabled(), app.getDeletedAt())
                || !BIZ_CODE.equals(app.getBizCode()) || !APP_CODE.equals(app.getAppCode())) {
            throw invalidScope();
        }
        var namespace = namespaces.findByBizCodeAndNamespaceCode(BIZ_CODE, NAMESPACE_CODE).orElseGet(() ->
                namespaces.insert(DdcNamespaceBO.builder().tenantId(owner).bizCode(BIZ_CODE).namespace(NAMESPACE_CODE)
                        .namespaceCode(NAMESPACE_CODE).enabled(true).createdAt(now).updatedAt(now).build()));
        if (!active(owner, namespace.getTenantId(), namespace.getId(), namespace.getEnabled(), namespace.getDeletedAt())
                || !BIZ_CODE.equals(namespace.getBizCode()) || !NAMESPACE_CODE.equals(namespace.getNamespaceCode())) {
            throw invalidScope();
        }

        var byNamespace = bindings.findAll(BIZ_CODE, NAMESPACE_CODE, null, null);
        var byApp = bindings.findAll(BIZ_CODE, null, null, APP_CODE);
        if (!validBindings(owner, namespace.getId(), app.getId(), byNamespace)
                || !validBindings(owner, namespace.getId(), app.getId(), byApp)
                || byNamespace.size() != byApp.size()) {
            throw invalidScope();
        }
        if (byNamespace.isEmpty()) {
            bindings.insert(DdcNamespaceEnvAppBindingBO.builder().tenantId(owner).namespaceId(namespace.getId())
                    .appId(app.getId()).envCode(ENV).enabled(true).createdAt(now).updatedAt(now).build());
        }
    }

    private static boolean validBindings(long owner, long namespaceId, long appId, List<DdcNamespaceEnvAppBindingBO> existing) {
        return existing.size() <= 1 && existing.stream().allMatch(binding ->
                active(owner, binding.getTenantId(), binding.getId(), binding.getEnabled(), binding.getDeletedAt())
                        && Objects.equals(binding.getNamespaceId(), namespaceId)
                        && Objects.equals(binding.getAppId(), appId) && ENV.equals(binding.getEnvCode())
                        && BIZ_CODE.equals(binding.getBizCode()) && NAMESPACE_CODE.equals(binding.getNamespaceCode())
                        && APP_CODE.equals(binding.getAppCode()));
    }

    private static boolean active(long owner, Long tenantId, Long id, Boolean enabled, LocalDateTime deletedAt) {
        return Objects.equals(owner, tenantId) && id != null && id > 0 && Boolean.TRUE.equals(enabled) && deletedAt == null;
    }

    private static DdcTenantIngressException invalidScope() {
        return new DdcTenantIngressException(409, "TENANT_INGRESS_METADATA_CONFLICT");
    }
}
