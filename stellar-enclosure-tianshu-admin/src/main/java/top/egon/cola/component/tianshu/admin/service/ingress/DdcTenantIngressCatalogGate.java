package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/** The step identity and durable release receipt shared by the publisher and worker. */
final class DdcTenantIngressCatalogGate {
    static final String STEP = "CATALOG_GATE";
    static final String WAITING = "WAITING_CATALOG";
    static final String WAITING_REASON = "TENANT_INGRESS_WAITING_CATALOG";
    static final String CONFLICT = "TENANT_INGRESS_CATALOG_GATE_CONFLICT";
    static final List<String> FULL_APPLICATIONS = List.of("portal", "tianquan-jianshen", "tianshu", "yuheng");

    private DdcTenantIngressCatalogGate() { }

    static boolean applies(DdcTenantIngressProvisioningProperties properties, String code, String mode) {
        return "create".equals(mode) && properties.catalogGatedBindings().contains(code);
    }

    static boolean pending(DdcTenantIngressStepBO step) {
        return STEP.equals(step.step()) && "PENDING".equals(step.state());
    }

    static boolean open(DdcTenantIngressProvisioningProperties properties, Instant now) {
        return properties.catalogGateExpiresAt() != null && now.isBefore(properties.catalogGateExpiresAt());
    }

    static String requestDigest(TenantIngressMaterialCodec codec, String commandDigest, Instant expiresAt) {
        return codec.digest(JsonNodeFactory.instance.objectNode()
                .put("commandDigest", commandDigest).put("expiresAt", expiresAt.toString()));
    }

    static String authorizationDigest(TenantIngressMaterialCodec codec, String commandDigest, String policyProfileDigest) {
        return codec.digest(JsonNodeFactory.instance.objectNode()
                .put("commandDigest", commandDigest).put("policyProfileDigest", policyProfileDigest));
    }

    static String releaseReceipt(TenantIngressMaterialCodec codec, String eventId, int attempt, String policyProfileDigest) {
        var result = JsonNodeFactory.instance.objectNode().put("state", "CONTINUED")
                .put("eventId", eventId).put("attempt", attempt).put("policyProfileDigest", policyProfileDigest);
        return new String(codec.canonicalBytes(result), StandardCharsets.UTF_8);
    }

    static ReleaseBO readRelease(TenantIngressMaterialCodec codec, DdcTenantIngressStepBO step, long owner, long revision) {
        if (!STEP.equals(step.step()) || !"SUCCEEDED".equals(step.state()) || step.result() == null) throw conflict();
        try {
            var node = DdcConfigCanonicalJson.parse(step.result().getBytes(StandardCharsets.UTF_8));
            if (!node.isObject() || node.size() != 4 || !"CONTINUED".equals(node.path("state").textValue())
                    || !node.path("attempt").isInt() || node.path("attempt").intValue() < 1) throw conflict();
            int attempt = node.path("attempt").intValue();
            String expectedId = DdcTenantIngressChangedEvent.catalogContinuationId(owner, step.changeId(), revision, attempt, step.code());
            String profile = node.path("policyProfileDigest").textValue();
            if (!expectedId.equals(node.path("eventId").textValue()) || profile == null || !profile.matches("[0-9a-f]{64}")
                    || !step.result().equals(releaseReceipt(codec, expectedId, attempt, profile))) throw conflict();
            return new ReleaseBO(expectedId, attempt, profile);
        } catch (IllegalArgumentException invalid) {
            throw conflict();
        }
    }

    static DdcTenantIngressException conflict() {
        return new DdcTenantIngressException(409, CONFLICT);
    }

    record ReleaseBO(String eventId, int attempt, String policyProfileDigest) { }
}
