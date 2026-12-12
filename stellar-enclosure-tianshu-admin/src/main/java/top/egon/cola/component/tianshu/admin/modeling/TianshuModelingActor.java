package top.egon.cola.component.tianshu.admin.modeling;

import java.util.Set;

public record TianshuModelingActor(
        long tenantId,
        String tenantCode,
        boolean superAdmin,
        Long userId,
        String username,
        Set<String> subscribedApps
) {
    public TianshuModelingActor {
        subscribedApps = subscribedApps == null ? Set.of() : Set.copyOf(subscribedApps);
    }

    public TianshuModelingActor(
            long tenantId,
            String tenantCode,
            boolean superAdmin,
            Long userId,
            String username
    ) {
        this(tenantId, tenantCode, superAdmin, userId, username, Set.of());
    }

    public boolean hasApp(String appCode) {
        return superAdmin || (appCode != null && subscribedApps.contains(appCode));
    }

    public void requireSuperAdmin() {
        if (!superAdmin) {
            throw TianshuModelingException.forbidden("仅平台系统管理员可维护平台基准主数据");
        }
    }
}
