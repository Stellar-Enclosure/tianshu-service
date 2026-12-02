package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

@Slf4j
public class DdcTenantIngressProvisionCommandFactory {
    private static final Set<String> REQUIRED_TEXT = Set.of("changeId", "originChangeId", "bindingCode", "desiredRevision",
            "requestDigest", "environment", "mode", "name", "host", "authHost");

    private final ObjectMapper mapper;
    private final TenantIngressMaterialCodec canonical;

    public DdcTenantIngressProvisionCommandFactory(ObjectMapper mapper) {
        this.mapper = mapper.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.canonical = new TenantIngressMaterialCodec(mapper);
    }

    public DdcTenantIngressProvisionCommandBO current(DdcTenantIngressDocumentBO document, TenantBO tenant, String changeId,
            long revision, String originChangeId) {
        if (!tenant.hostname().equals(tenant.code() + "." + document.domainSuffix()) || !document.tenants().contains(tenant)) {
            throw invalidCurrent();
        }
        var provisioning = tenant.provisioning();
        try {
            return new DdcTenantIngressProvisionCommandBO(changeId, originChangeId == null ? changeId : originChangeId,
                    tenant.code(), Long.toString(revision), document.digest(), document.environment(), provisioning.mode(), tenant.name(),
                    tenant.hostname(), "auth-" + tenant.hostname(), provisioning.initialAdminSubject(), provisioning.identityTenantId(),
                    tenant.applications().stream().sorted().toList());
        } catch (IllegalArgumentException rejected) {
            throw invalidCurrent();
        }
    }

    public DdcTenantIngressProvisionCommandBO origin(DdcTenantIngressIntentBO intent) {
        try {
            String frozen = intent.originDefinition();
            if (frozen == null || frozen.length() > 8192) throw invalid();
            JsonNode node = mapper.readTree(frozen);
            requireFrozenShape(node);
            var command = mapper.treeToValue(node, DdcTenantIngressProvisionCommandBO.class);
            if (!Objects.equals(intent.originChangeId(), command.changeId()) || !command.changeId().equals(command.originChangeId())
                    || !Objects.equals(intent.originDigest(), canonical.digest(node))
                    || !Long.toString(intent.originRevision()).equals(command.desiredRevision())
                    || !Objects.equals(intent.environment(), command.environment()) || !Objects.equals(intent.code(), command.bindingCode())
                    || !Objects.equals(intent.host(), command.host()) || !Objects.equals(intent.authHost(), command.authHost())
                    || !Objects.equals(intent.mode(), command.mode()) || !Objects.equals(intent.initialAdminSubject(), command.initialAdminSubject())
                    || !Objects.equals(Objects.toString(intent.requestedAdoptId(), null), command.identityTenantId())
                    || !frozen.equals(canonical(command))) {
                throw invalid();
            }
            return command;
        } catch (IOException | IllegalArgumentException rejected) {
            throw invalid();
        }
    }

    public String canonical(DdcTenantIngressProvisionCommandBO command) {
        return new String(canonical.canonicalBytes(wire(command)), StandardCharsets.UTF_8);
    }

    public String digest(DdcTenantIngressProvisionCommandBO command) {
        return canonical.digest(wire(command));
    }

    ObjectNode wire(DdcTenantIngressProvisionCommandBO command) {
        var node = mapper.createObjectNode()
                .put("changeId", command.changeId()).put("originChangeId", command.originChangeId())
                .put("bindingCode", command.bindingCode()).put("desiredRevision", command.desiredRevision())
                .put("requestDigest", command.requestDigest()).put("environment", command.environment())
                .put("mode", command.mode()).put("name", command.name()).put("host", command.host())
                .put("authHost", command.authHost()).put("initialAdminSubject", command.initialAdminSubject())
                .put("identityTenantId", command.identityTenantId());
        command.applications().forEach(node.putArray("applications")::add);
        return node;
    }

    private static void requireFrozenShape(JsonNode node) {
        if (node == null || !node.isObject() || node.size() != 13
                || REQUIRED_TEXT.stream().anyMatch(name -> !node.path(name).isTextual())
                || !nullableText(node.get("initialAdminSubject")) || !nullableText(node.get("identityTenantId"))
                || !node.path("applications").isArray() || node.path("applications").size() > 4) {
            throw invalid();
        }
        for (JsonNode app : node.path("applications")) {
            if (!app.isTextual()) throw invalid();
        }
    }

    private static boolean nullableText(JsonNode node) {
        return node != null && (node.isNull() || node.isTextual());
    }

    private static DdcTenantIngressException invalidCurrent() {
        return new DdcTenantIngressException(400, "TENANT_INGRESS_OWNER_COMMAND_INVALID");
    }

    private static DdcTenantIngressException invalid() {
        return new DdcTenantIngressException(503, "TENANT_INGRESS_ORIGIN_DEFINITION_INVALID");
    }
}
