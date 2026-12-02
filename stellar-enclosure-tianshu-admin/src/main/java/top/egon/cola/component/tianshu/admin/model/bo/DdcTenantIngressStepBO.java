package top.egon.cola.component.tianshu.admin.model.bo;

/** One durable operation and its retry or successful result. */
public record DdcTenantIngressStepBO(
        long id,
        String changeId,
        String code,
        String step,
        String requestDigest,
        String state,
        String result,
        String errorCode,
        long version) {
}
