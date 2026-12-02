package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.Schema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.ProvisioningBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.io.StringReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Single boundary for the reserved ingress YAML and canonical accepted input. */
@Slf4j
@Service("ddcTenantIngressDocumentValidator")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressDocumentValidator {
    private static final int MAX_UTF8_BYTES = 256 * 1024;
    private static final int MAX_DEPTH = 20;
    private static final int MAX_TENANTS = 100;
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final Pattern CODE = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");
    private static final Pattern SUBJECT = Pattern.compile("[A-Za-z0-9._:@-]+");
    private static final Pattern BIGINT = Pattern.compile("[1-9][0-9]{0,18}");
    private static final Pattern JSON_INTEGER = Pattern.compile("-?(?:0|[1-9][0-9]{0,63})");
    private static final Pattern JSON_DECIMAL = Pattern.compile("-?(?:0|[1-9][0-9]{0,63})(?:\\.[0-9]{1,64})?(?:[eE][+-]?[0-9]{1,4})?");

    @Qualifier("ddcTenantIngressDraft07Schema")
    private final Schema schema;
    @Qualifier("ddcTenantIngressInputMaterialCodec")
    private final TenantIngressMaterialCodec codec;

    public DdcTenantIngressDocumentBO parse(String yaml) {
        JsonNode root = readYaml(yaml);
        checkBindingConflicts(root.path("tenantIngress"));
        validateSchema(root);

        ObjectNode ingress = (ObjectNode) root.get("tenantIngress");
        String environment = ingress.get("environment").textValue();
        String suffix = ingress.get("domainSuffix").textValue();
        var tenants = new ArrayList<ObjectNode>();
        ingress.get("tenants").forEach(tenant -> tenants.add((ObjectNode) tenant));
        tenants.sort(Comparator.comparing(tenant -> tenant.get("code").textValue()));

        var orderedTenants = JSON.arrayNode();
        var tenantFacts = new ArrayList<TenantBO>(tenants.size());
        for (ObjectNode tenant : tenants) {
            tenantFacts.add(readTenant(tenant, suffix));
            orderedTenants.add(tenant);
        }
        ingress.set("tenants", orderedTenants);
        // Draft-07 const treats 1 and 1.0 as equal; the canonical input uses the integer representation.
        ingress.put("schemaVersion", 1);
        byte[] canonical = codec.canonicalBytes(root);
        return new DdcTenantIngressDocumentBO(environment, suffix, tenantFacts,
                new String(canonical, StandardCharsets.UTF_8), codec.digest(root));
    }

    private static JsonNode readYaml(String source) {
        if (source == null || source.length() > MAX_UTF8_BYTES || !StandardCharsets.UTF_8.newEncoder().canEncode(source)
                || source.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) {
            throw yamlInvalid();
        }
        var options = new LoaderOptions();
        options.setCodePointLimit(MAX_UTF8_BYTES);
        options.setNestingDepthLimit(MAX_DEPTH);
        options.setMaxAliasesForCollections(0);
        options.setAllowDuplicateKeys(false);
        options.setAllowRecursiveKeys(false);
        options.setMergeOnCompose(false);
        options.setTagInspector(tag -> false);
        try {
            return toJson(new Yaml(new SafeConstructor(options)).compose(new StringReader(source)), 0);
        } catch (YAMLException | NumberFormatException invalid) {
            throw yamlInvalid();
        }
    }

    private static JsonNode toJson(Node node, int depth) {
        if (node == null || node.getAnchor() != null) throw yamlInvalid();
        if (node instanceof ScalarNode scalar) return scalarJson(scalar);
        if (depth >= MAX_DEPTH) throw yamlInvalid();
        if (node instanceof MappingNode mapping && Tag.MAP.equals(node.getTag())) {
            ObjectNode result = JSON.objectNode();
            for (var entry : mapping.getValue()) {
                if (!(entry.getKeyNode() instanceof ScalarNode key) || key.getAnchor() != null
                        || !Tag.STR.equals(key.getTag()) || "<<".equals(key.getValue()) || result.has(key.getValue())
                        || !StandardCharsets.UTF_8.newEncoder().canEncode(key.getValue())) {
                    throw yamlInvalid();
                }
                result.set(key.getValue(), toJson(entry.getValueNode(), depth + 1));
            }
            return result;
        }
        if (node instanceof SequenceNode sequence && Tag.SEQ.equals(node.getTag())) {
            var result = JSON.arrayNode();
            sequence.getValue().forEach(value -> result.add(toJson(value, depth + 1)));
            return result;
        }
        throw yamlInvalid();
    }

    private static JsonNode scalarJson(ScalarNode scalar) {
        String value = scalar.getValue();
        Tag tag = scalar.getTag();
        if (Tag.STR.equals(tag) && StandardCharsets.UTF_8.newEncoder().canEncode(value)) return JSON.textNode(value);
        if (Tag.NULL.equals(tag) && (value.isEmpty() || "~".equals(value) || "null".equalsIgnoreCase(value))) return JSON.nullNode();
        if (Tag.BOOL.equals(tag) && ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value))) {
            return JSON.booleanNode(Boolean.parseBoolean(value));
        }
        if (Tag.INT.equals(tag) && JSON_INTEGER.matcher(value).matches()) return JSON.numberNode(new BigInteger(value));
        if (Tag.FLOAT.equals(tag) && JSON_DECIMAL.matcher(value).matches()) return JSON.numberNode(new BigDecimal(value));
        throw yamlInvalid();
    }

    private void validateSchema(JsonNode document) {
        boolean valid;
        try {
            valid = schema.validate(document).isEmpty();
        } catch (RuntimeException failure) {
            log.warn("Tenant ingress schema validation failed ({})", failure.getClass().getSimpleName());
            throw new DdcTenantIngressException(503, "TENANT_INGRESS_SCHEMA_UNAVAILABLE");
        }
        if (!valid) throw schemaInvalid();
    }

    private static void checkBindingConflicts(JsonNode ingress) {
        JsonNode tenants = ingress.path("tenants");
        if (!tenants.isArray() || tenants.size() > MAX_TENANTS) return;
        String suffix = ingress.path("domainSuffix").textValue();
        var codes = new HashSet<String>();
        var hosts = new HashSet<String>();
        for (JsonNode tenant : tenants) {
            String code = tenant.path("code").textValue();
            if (code != null && CODE.matcher(code).matches() && code.length() >= 3 && code.length() <= 32) {
                if (code.startsWith("auth-") || !codes.add(code)
                        || suffix != null && !hosts.add(hostKey("auth-" + code + "." + suffix))) {
                    throw bindingConflict();
                }
            }
            String host = tenant.path("hostname").textValue();
            if (host != null && !host.isBlank() && !hosts.add(hostKey(host))) throw bindingConflict();
        }
    }

    private static String hostKey(String host) {
        String normalized = host.strip().toLowerCase(Locale.ROOT);
        return normalized.endsWith(".") ? normalized.substring(0, normalized.length() - 1) : normalized;
    }

    private static TenantBO readTenant(ObjectNode tenant, String suffix) {
        String code = tenant.get("code").textValue();
        String host = tenant.get("hostname").textValue();
        if (!CODE.matcher(code).matches() || !host.equals(code + "." + suffix)) throw schemaInvalid();
        JsonNode provisioning = tenant.get("provisioning");
        String mode = provisioning.get("mode").textValue();
        String subject = provisioning.path("initialAdminSubject").textValue();
        String identity = provisioning.path("identityTenantId").textValue();
        requireExactProvisioning(mode, subject, identity);

        var applications = new ArrayList<String>();
        tenant.get("applications").forEach(app -> applications.add(app.textValue()));
        applications.sort(String::compareTo);
        var orderedApps = JSON.arrayNode();
        applications.forEach(orderedApps::add);
        tenant.set("applications", orderedApps);

        return new TenantBO(code, tenant.get("name").textValue(), host, tenant.get("enabled").booleanValue(),
                new ProvisioningBO(mode, subject, identity), applications);
    }

    private static void requireExactProvisioning(String mode, String subject, String identity) {
        // Exact matching closes the final-line-terminator case permitted by a pattern anchor.
        if ("create".equals(mode)) {
            if (!SUBJECT.matcher(subject).matches()) throw schemaInvalid();
            return;
        }
        if (!BIGINT.matcher(identity).matches()
                || identity.length() == 19 && identity.compareTo(Long.toString(Long.MAX_VALUE)) > 0) {
            throw schemaInvalid();
        }
    }

    private static DdcTenantIngressException bindingConflict() {
        return new DdcTenantIngressException(409, "TENANT_INGRESS_BINDING_CONFLICT");
    }

    private static DdcTenantIngressException yamlInvalid() {
        return new DdcTenantIngressException(400, "TENANT_INGRESS_YAML_INVALID");
    }

    private static DdcTenantIngressException schemaInvalid() {
        return new DdcTenantIngressException(400, "TENANT_INGRESS_SCHEMA_INVALID");
    }
}
