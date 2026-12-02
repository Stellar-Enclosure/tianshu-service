package top.egon.cola.component.tianshu.admin.model.bo;

/** Same-statement projection of an immutable release and its current host-level admission fence. */
public record DdcTenantIngressLeaseRowBO(
        String host, long identityTenantId, long revision, long fence,
        long revisionFence, boolean revoked, String state, String digest, String material) {

    public KnownRevisionBO key() {
        return new KnownRevisionBO(host, revision);
    }

    public record KnownRevisionBO(String host, long revision) {
    }
}
