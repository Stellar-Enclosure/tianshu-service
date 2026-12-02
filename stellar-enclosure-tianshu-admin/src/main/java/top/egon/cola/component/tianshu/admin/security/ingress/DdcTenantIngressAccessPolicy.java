package top.egon.cola.component.tianshu.admin.security.ingress;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigItemBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcTenantIngressScopeVO;
import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;

import java.io.Serial;
import java.util.Objects;
import java.util.Set;

/** Identifies the control document independently of its optional visibility binding. */
@Slf4j
@Component("ddcTenantIngressAccessPolicy")
@EnableConfigurationProperties(DdcTenantIngressControlProperties.class)
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressAccessPolicy {
    public static final String BIZ_CODE = "xingyuan";
    public static final String NAMESPACE_CODE = "platform-tenant-ingress";
    public static final String ENV = "test";
    public static final String APP_CODE = "tenant-ingress";
    public static final String RESOURCE_NAME = "application.yml";
    public static final String FORMAT = "YAML";
    public static final String FORBIDDEN_CODE = "TIANSHU_TENANT_INGRESS_SCOPE_FORBIDDEN";

    private static final DdcTenantIngressScopeVO RESERVED_SCOPE =
            new DdcTenantIngressScopeVO(BIZ_CODE, NAMESPACE_CODE, ENV, APP_CODE, RESOURCE_NAME);
    private static final Set<String> PERMISSIONS = Set.of(DdcPermissionCodes.TENANT_INGRESS_READ,
            DdcPermissionCodes.TENANT_INGRESS_WRITE, DdcPermissionCodes.TENANT_INGRESS_PUBLISH);

    private final DdcTenantIngressControlProperties properties;
    @Qualifier("ddcTenantRegistry") private final DdcTenantRegistry tenants;

    public String controlOwnerIdentityTenantId() {
        return properties.controlOwnerIdentityTenantId().toString();
    }

    public static boolean isReservedApp(String bizCode, String appCode) {
        return BIZ_CODE.equals(bizCode) && APP_CODE.equals(appCode);
    }

    public static boolean isReservedNamespace(String bizCode, String namespaceCode) {
        return BIZ_CODE.equals(bizCode) && NAMESPACE_CODE.equals(namespaceCode);
    }

    public static boolean isReservedBinding(String bizCode, String namespaceCode, String appCode) {
        return isReservedNamespace(bizCode, namespaceCode) || isReservedApp(bizCode, appCode);
    }

    public static boolean isReservedDocument(String bizCode, String env, String appCode, String resourceName) {
        return isReservedApp(bizCode, appCode) && ENV.equals(env) && RESOURCE_NAME.equals(resourceName);
    }

    public static boolean isReservedDocument(DdcConfigItemBO item) {
        return isReservedDocument(item.getBizCode(), item.getEnv(), item.getAppCode(), item.getResourceName());
    }

    public static boolean isReservedDocument(DdcPublishTaskBO task) {
        return isReservedDocument(task.getBizCode(), task.getEnv(), task.getAppCode(), task.getResourceName());
    }

    public boolean canRead() {
        return authorizedContext(DdcPermissionCodes.TENANT_INGRESS_READ) != null;
    }

    public DdcTenantIngressScopeVO excludedScope() {
        return canRead() ? null : RESERVED_SCOPE;
    }

    public DdcTenantContextDTO requireControlOwner(String permissionCode) {
        var context = authorizedContext(permissionCode);
        if (context == null) {
            log.debug("Rejected access to the tenant ingress control scope");
            throw new Forbidden();
        }
        return context;
    }

    public void requireScope(String permissionCode, String bizCode, String env, String appCode, String resourceName) {
        if (isReservedDocument(bizCode, env, appCode, resourceName)) {
            requireControlOwner(permissionCode);
        }
    }

    public void requireRead(DdcConfigItemBO item) {
        if (isReservedDocument(item)) {
            requireDataTenant(DdcPermissionCodes.TENANT_INGRESS_READ, item.getTenantId());
        }
    }

    public void requireRead(DdcPublishTaskBO task) {
        if (isReservedDocument(task)) {
            requireDataTenant(DdcPermissionCodes.TENANT_INGRESS_READ, task.getTenantId());
        }
    }

    public void requireWriteDraft(String bizCode, String namespaceCode, String env, String appCode,
            String resourceName, String format) {
        if (isReservedApp(bizCode, appCode)) {
            requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_WRITE);
            requireCanonicalDocument(bizCode, namespaceCode, env, appCode, resourceName, format);
        }
    }

    public void requireWrite(DdcConfigItemBO item) {
        requireDocumentCommand(DdcPermissionCodes.TENANT_INGRESS_WRITE, item);
    }

    public void requirePublish(String bizCode, String env, String appCode, String resourceName, String format) {
        if (isReservedApp(bizCode, appCode)) {
            requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_PUBLISH);
            requireCanonicalDocument(bizCode, null, env, appCode, resourceName, format);
        }
    }

    public void requirePublish(DdcConfigItemBO item) {
        requireDocumentCommand(DdcPermissionCodes.TENANT_INGRESS_PUBLISH, item);
    }

    public void requirePublish(DdcPublishTaskBO task) {
        if (isReservedDocument(task)) {
            requireDataTenant(DdcPermissionCodes.TENANT_INGRESS_PUBLISH, task.getTenantId());
        }
    }

    public static void requireDeletable(String bizCode, String env, String appCode, String resourceName) {
        if (isReservedDocument(bizCode, env, appCode, resourceName)) {
            throw new Forbidden();
        }
    }

    public static void requireMutableMetadata(String bizCode, String namespaceCode, String appCode) {
        if (isReservedBinding(bizCode, namespaceCode, appCode)) {
            throw new Forbidden();
        }
    }

    public static void requireNewApplicationCode(String appCode) {
        if (APP_CODE.equals(appCode)) {
            throw new Forbidden();
        }
    }

    private void requireDocumentCommand(String permissionCode, DdcConfigItemBO item) {
        if (isReservedApp(item.getBizCode(), item.getAppCode())) {
            requireDataTenant(permissionCode, item.getTenantId());
            requireCanonicalDocument(item.getBizCode(), item.getNamespace(), item.getEnv(), item.getAppCode(),
                    item.getResourceName(), item.getFormat());
        }
    }

    private static void requireCanonicalDocument(String bizCode, String namespaceCode, String env, String appCode,
            String resourceName, String format) {
        if (!isReservedDocument(bizCode, env, appCode, resourceName) || !FORMAT.equals(format)
                || (namespaceCode != null && !NAMESPACE_CODE.equals(namespaceCode))) {
            throw new Forbidden();
        }
    }

    private void requireDataTenant(String permissionCode, Long tenantId) {
        if (!Objects.equals(requireControlOwner(permissionCode).tenantId(), tenantId)) {
            throw new Forbidden();
        }
    }

    private DdcTenantContextDTO authorizedContext(String permissionCode) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (permissionCode == null || !PERMISSIONS.contains(permissionCode) || authentication == null
                || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken
                || !(authentication.getPrincipal() instanceof Rbac3UserDetails user)
                || !controlOwnerIdentityTenantId().equals(user.tenantId()) || !user.hasPermission(permissionCode)) {
            return null;
        }
        try {
            var context = tenants.resolveUserContext(user.tenantId(), user.identitySub());
            return Long.toString(context.tenantId()).equals(MDC.get("tenantId"))
                    && context.actor().equals(MDC.get("userId")) ? context : null;
        } catch (IllegalArgumentException unavailableTenant) {
            return null;
        }
    }

    public static final class Forbidden extends AccessDeniedException {
        @Serial private static final long serialVersionUID = 1L;

        public Forbidden() {
            super(FORBIDDEN_CODE);
        }
    }
}
