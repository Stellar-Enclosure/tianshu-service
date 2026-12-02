package top.egon.cola.component.tianshu.admin.model.bo;

/** A permanent reservation and its current identity and fence. */
public record DdcTenantIngressIntentBO(
        long id,
        String environment,
        String code,
        String host,
        String authHost,
        String mode,
        Long requestedAdoptId,
        String initialAdminSubject,
        Long identityTenantId,
        String originChangeId,
        long originRevision,
        String originDigest,
        String originDefinition,
        long fence,
        boolean revoked,
        long version) {
}
