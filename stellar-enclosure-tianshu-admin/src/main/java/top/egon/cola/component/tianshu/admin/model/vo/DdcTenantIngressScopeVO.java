package top.egon.cola.component.tianshu.admin.model.vo;

/** Reserved configuration and metadata keys passed as bound values to existing queries. */
public record DdcTenantIngressScopeVO(
        String bizCode, String namespaceCode, String env, String appCode, String resourceName) {
}
