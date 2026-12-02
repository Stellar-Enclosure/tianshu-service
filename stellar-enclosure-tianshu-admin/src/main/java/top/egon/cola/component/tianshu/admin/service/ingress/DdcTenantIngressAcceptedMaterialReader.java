package top.egon.cola.component.tianshu.admin.service.ingress;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDesiredBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.nio.charset.StandardCharsets;

/** The same immutable accepted input boundary is used by the publisher and the lite worker. */
@Slf4j
@Component("ddcTenantIngressAcceptedMaterialReader")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressAcceptedMaterialReader {
    private static final int MAX_ENVELOPE_BYTES = 300_000;
    @Qualifier("ddcTenantIngressInputMaterialCodec") private final TenantIngressMaterialCodec codec;
    @Qualifier("ddcTenantIngressDocumentValidator") private final DdcTenantIngressDocumentValidator validator;

    public DdcTenantIngressDocumentBO read(DdcTenantIngressDesiredBO desired) {
        try {
            if (desired == null || desired.material() == null || desired.material().length() > MAX_ENVELOPE_BYTES) throw invalid();
            byte[] material = desired.material().getBytes(StandardCharsets.UTF_8);
            if (material.length > MAX_ENVELOPE_BYTES) throw invalid();
            var tree = DdcConfigCanonicalJson.parse(material);
            if (!tree.isObject() || tree.size() != 3 || !tree.path("schemaVersion").isInt()
                    || tree.path("schemaVersion").intValue() != 1
                    || !"TENANT_INGRESS_DESIRED".equals(tree.path("kind").textValue()) || !tree.path("document").isObject()
                    || !desired.digest().equals(codec.digest(tree))
                    || !desired.material().equals(new String(codec.canonicalBytes(tree), StandardCharsets.UTF_8))) throw invalid();
            return validator.parse(new String(codec.canonicalBytes(tree.path("document")), StandardCharsets.UTF_8));
        } catch (RuntimeException failure) {
            throw invalid();
        }
    }
    private static DdcTenantIngressException invalid() {
        return new DdcTenantIngressException(503, "TENANT_INGRESS_ACCEPTED_MATERIAL_UNAVAILABLE");
    }
}
