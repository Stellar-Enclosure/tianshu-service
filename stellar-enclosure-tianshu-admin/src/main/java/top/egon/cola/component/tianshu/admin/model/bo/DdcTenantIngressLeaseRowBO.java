package top.egon.cola.component.tianshu.admin.model.bo;

import java.time.Instant;

/** Same-statement projection of an immutable release and its current host-level admission fence. */
public record DdcTenantIngressLeaseRowBO(
        String host, long identityTenantId, long revision, long fence,
        long revisionFence, boolean revoked, String state, String digest, String material, boolean retired) {

    public DdcTenantIngressLeaseRowBO(String host, long identityTenantId, long revision, long fence,
            long revisionFence, boolean revoked, String state, String digest, String material) {
        this(host, identityTenantId, revision, fence, revisionFence, revoked, state, digest, material, false);
    }

    public KnownRevisionBO key() {
        return new KnownRevisionBO(host, revision);
    }

    public record PublicationSnapshotBO(long id, long bindingId, long identityTenantId, String host,
                                        long revision, long fence, long currentFence, boolean bindingRevoked,
                                        String digest, String material, String state, long version,
                                        Instant drainObservedAt, Instant retiredAt) {
        public boolean logicallyRevoked() { return bindingRevoked || fence != currentFence || "REVOKED".equals(state); }
    }

    public record KnownRevisionBO(String host, long revision) {
    }
}
