package top.egon.cola.component.tianshu.admin.modeling;

public record TianshuModelingActor(
        long tenantId,
        String tenantCode,
        boolean superAdmin,
        Long userId,
        String username
) {
    public void requireSuperAdmin() {
        if (!superAdmin) {
            throw TianshuModelingException.forbidden("仅平台系统管理员可维护平台基准主数据");
        }
    }
}
