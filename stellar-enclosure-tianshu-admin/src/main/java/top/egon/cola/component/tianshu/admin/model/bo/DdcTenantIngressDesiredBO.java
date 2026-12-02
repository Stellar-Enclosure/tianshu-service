package top.egon.cola.component.tianshu.admin.model.bo;

/** The accepted document and origin envelope for one configuration revision. */
public record DdcTenantIngressDesiredBO(
        long id,
        long configItemId,
        long revision,
        String changeId,
        String material,
        String digest,
        String state,
        int attempt,
        long version) {
}
