package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressFormats;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.AUTHORIZATION_POLICY_PROFILE_VERSION;

/** Validates the complete owner wire representation before success can leave the adapter. */
@Slf4j
public class DdcTenantIngressOwnerReceiptCodec {
    static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final Set<String> IDENTITY_FIELDS = Set.of("outcome", "step", "changeId", "originChangeId", "bindingCode",
            "desiredRevision", "requestDigest", "environment", "mode", "identityTenantId", "identityTenantCode", "adminSubject",
            "tenantState", "identityState", "membershipState", "issuer", "applications");
    private static final Set<String> AUTHORIZATION_FIELDS = Set.of("outcome", "step", "changeId", "bindingCode", "desiredRevision",
            "requestDigest", "environment", "identityTenantId", "applications");
    private static final Set<String> AUTHORIZATION_V2_FIELDS = Set.of("outcome", "step", "changeId", "bindingCode", "desiredRevision",
            "requestDigest", "environment", "identityTenantId", "applications", "policyProfileVersion", "policyProfileDigest",
            "applicationResults");
    private static final Set<String> APPLICATION_RESULT_FIELDS = Set.of("application", "decision");
    private static final Set<String> SKIP_DEFAULT_ROLE_APPS = Set.of("portal", "tianquan-jianshen");
    private static final Set<String> APPLICATION_FIELDS = Set.of("app", "registrationId", "clientId", "resource", "redirectUri",
            "popupRedirectUri", "embeddedPopupRedirectUri", "scopes");
    private static final String CLIENTS = "CLIENTS";
    private static final String ACTIVE = "ACTIVE";
    private final ObjectMapper reader;
    private final TenantIngressMaterialCodec canonical;

    public DdcTenantIngressOwnerReceiptCodec(ObjectMapper mapper) {
        this.reader = mapper.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.reader.getFactory().setStreamReadConstraints(StreamReadConstraints.builder()
                .maxNestingDepth(24).maxStringLength(4096).maxNameLength(64).build());
        this.canonical = new TenantIngressMaterialCodec(mapper);
    }

    String identity(byte[] response, DdcTenantIngressProvisionCommandBO command, String step) {
        var node = read(response);
        requireIdentity(node, expected(command), step);
        return canonical(node);
    }

    public IdentityReceiptBO readIdentity(DdcTenantIngressProvisionCommandBO command, String canonicalReceipt, String step) {
        if (!"IDENTITY".equals(step) && !CLIENTS.equals(step)) throw invalid();
        var node = readStored(canonicalReceipt);
        requireIdentity(node, expected(command), step);
        if (!canonicalReceipt.equals(canonical(node))) throw invalid();
        return new IdentityReceiptBO(text(node, "identityTenantId"), optionalText(node, "adminSubject"));
    }

    private static IdentityExpectationBO expected(DdcTenantIngressProvisionCommandBO command) {
        return new IdentityExpectationBO(command.changeId(), command.originChangeId(), command.bindingCode(),
                command.desiredRevision(), command.requestDigest(), command.environment(), command.mode(), command.host(),
                command.authHost(), command.initialAdminSubject(), command.identityTenantId(), command.applications());
    }

    String authorization(byte[] response, DdcTenantIngressProvisionCommandBO command, String verifiedIdentityTenantId,
            String policyProfileDigest) {
        var node = read(response);
        requireAuthorization(node, command, verifiedIdentityTenantId, policyProfileDigest);
        return canonical(node);
    }

    void readAuthorization(String receipt, DdcTenantIngressProvisionCommandBO command, String verifiedIdentityTenantId,
            String policyProfileDigest) {
        var node = readStored(receipt);
        requireAuthorization(node, command, verifiedIdentityTenantId, policyProfileDigest);
        if (!receipt.equals(canonical(node))) throw invalid();
    }

    private static void requireAuthorization(JsonNode node, DdcTenantIngressProvisionCommandBO command,
            String verifiedIdentityTenantId, String policyProfileDigest) {
        fields(node, policyProfileDigest == null ? AUTHORIZATION_FIELDS : AUTHORIZATION_V2_FIELDS);
        String outcome = text(node, "outcome");
        if (!"PRESERVED".equals(outcome) && !("create".equals(command.mode()) && "PROVISIONED".equals(outcome))) {
            throw invalid();
        }
        requireText(node, "step", "AUTHORIZATION");
        requireText(node, "changeId", command.changeId());
        requireText(node, "bindingCode", command.bindingCode());
        requireText(node, "desiredRevision", command.desiredRevision());
        requireText(node, "requestDigest", command.requestDigest());
        requireText(node, "environment", command.environment());
        requireText(node, "identityTenantId", verifiedIdentityTenantId);
        if (!command.applications().equals(texts(node.get("applications"), 4))) throw invalid();
        if (policyProfileDigest != null) requireApplicationResults(node, command, policyProfileDigest, outcome);
    }

    private static void requireApplicationResults(JsonNode node, DdcTenantIngressProvisionCommandBO command,
            String policyProfileDigest, String outcome) {
        var version = node.path("policyProfileVersion");
        if (!version.isInt() || version.intValue() != AUTHORIZATION_POLICY_PROFILE_VERSION) throw invalid();
        requireText(node, "policyProfileDigest", policyProfileDigest);
        var results = node.path("applicationResults");
        if (!results.isArray() || results.size() != command.applications().size()) throw invalid();
        boolean initialized = false;
        for (int index = 0; index < results.size(); index++) {
            JsonNode result = results.get(index);
            fields(result, APPLICATION_RESULT_FIELDS);
            String app = command.applications().get(index);
            requireText(result, "application", app);
            if ("adopt".equals(command.mode())) {
                requireText(result, "decision", "PRESERVED");
            } else if (SKIP_DEFAULT_ROLE_APPS.contains(app)) {
                requireText(result, "decision", "SKIP_DEFAULT_ROLE");
            } else {
                String decision = text(result, "decision");
                if (!Set.of("INITIALIZED", "ALREADY_INITIALIZED").contains(decision)) throw invalid();
                initialized |= "INITIALIZED".equals(decision);
            }
        }
        if (!(initialized ? "PROVISIONED" : "PRESERVED").equals(outcome)) throw invalid();
    }

    ClientsReceiptBO clients(String response, String bindingCode, String revision, String requestDigest, String environment,
            String mode, String host, String authHost, String adminSubject, String verifiedIdentityTenantId,
            List<String> expectedApps) {
        var node = readStored(response);
        var expected = new IdentityExpectationBO(null, null, bindingCode, revision, requestDigest, environment, mode,
                host, authHost, adminSubject, verifiedIdentityTenantId, expectedApps);
        return new ClientsReceiptBO(text(node, "issuer"), requireIdentity(node, expected, CLIENTS));
    }

    private static List<PublicClientBO> requireIdentity(JsonNode node, IdentityExpectationBO expected, String step) {
        fields(node, IDENTITY_FIELDS);
        requireText(node, "outcome", step == null ? "VALIDATED" : "COMPLETED");
        requireOptionalText(node, "step", step);
        String changeId = text(node, "changeId");
        String originChangeId = text(node, "originChangeId");
        if (!operationId(changeId) || !operationId(originChangeId)
                || expected.changeId() != null && !expected.changeId().equals(changeId)
                || expected.originChangeId() != null && !expected.originChangeId().equals(originChangeId)) {
            throw invalid();
        }
        requireText(node, "bindingCode", expected.bindingCode());
        requireText(node, "desiredRevision", expected.revision());
        requireText(node, "requestDigest", expected.requestDigest());
        requireText(node, "environment", expected.environment());
        requireText(node, "mode", expected.mode());
        requireIdentityFacts(node, expected, step);
        if (!CLIENTS.equals(step)) {
            requireOptionalText(node, "issuer", null);
            if (!texts(node.get("applications"), 0).isEmpty()) throw invalid();
            return List.of();
        }
        requireText(node, "issuer", "https://" + expected.authHost());
        return registrations(node.get("applications"), expected);
    }

    private static void requireIdentityFacts(JsonNode node, IdentityExpectationBO expected, String step) {
        boolean create = "create".equals(expected.mode());
        String tenantId = optionalText(node, "identityTenantId");
        if (tenantId == null) {
            if (!create || step != null || expected.tenantId() != null) throw invalid();
            requireOptionalText(node, "tenantState", null);
            requireOptionalText(node, "identityTenantCode", null);
        } else {
            if (!positiveLong(tenantId) || expected.tenantId() != null && !expected.tenantId().equals(tenantId)
                    || !text(node, "identityTenantCode").matches("[a-z0-9][a-z0-9-]{0,63}")) {
                throw invalid();
            }
            if (create) requireText(node, "identityTenantCode", expected.bindingCode());
            requireText(node, "tenantState", ACTIVE);
        }
        requireOptionalText(node, "adminSubject", create ? expected.adminSubject() : null);
        requireOptionalText(node, "identityState", create ? ACTIVE : null);
        requireOptionalText(node, "membershipState", create && tenantId != null ? ACTIVE : null);
    }

    private static List<PublicClientBO> registrations(JsonNode apps, IdentityExpectationBO expected) {
        if (!apps.isArray() || apps.size() != expected.apps().size() || apps.isEmpty() || apps.size() > 4) throw invalid();
        var accepted = new ArrayList<PublicClientBO>(apps.size());
        var clientIds = new HashSet<String>();
        var audiences = new HashSet<String>();
        for (JsonNode node : apps) {
            fields(node, APPLICATION_FIELDS);
            String app = text(node, "app");
            if (!app.equals(expected.apps().get(accepted.size()))) throw invalid();
            PublicClientBO registration = registration(node, app, expected.host());
            if (!clientIds.add(registration.clientId()) || !audiences.add(registration.resource())) throw invalid();
            accepted.add(registration);
        }
        return List.copyOf(accepted);
    }

    private static PublicClientBO registration(JsonNode node, String app, String host) {
        String shortCode = "tianquan-jianshen".equals(app) ? "jianshen" : app;
        String id = shortCode + "-path-v1";
        String origin = "https://" + host;
        String api = origin + "/" + shortCode;
        requireText(node, "registrationId", id);
        String client = text(node, "clientId");
        if (!client.matches("[A-Za-z0-9._-]{1,128}")) throw invalid();
        requireText(node, "resource", api + "/api");
        String redirect = api + "/auth/oidc/callback/" + id;
        String popup = "portal".equals(app) ? null : api + "/auth/oidc/popup/" + id;
        String embedded = "portal".equals(app) ? null : origin + "/auth/oidc/child-popup/" + app + "/" + id;
        requireText(node, "redirectUri", redirect);
        requireOptionalText(node, "popupRedirectUri", popup);
        requireOptionalText(node, "embeddedPopupRedirectUri", embedded);
        List<String> scopes = texts(node.get("scopes"), 64);
        if (!scopes.containsAll(List.of("openid", "profile", app + ":entry"))
                || !scopes.equals(scopes.stream().distinct().sorted().toList())
                || scopes.stream().anyMatch(scope -> !scope.matches("[A-Za-z0-9._:-]{1,128}"))) {
            throw invalid();
        }
        return new PublicClientBO(app, id, client, text(node, "resource"), redirect, popup, embedded, scopes);
    }

    private JsonNode readStored(String response) {
        if (response == null || response.length() > MAX_RESPONSE_BYTES) throw invalid();
        return read(response.getBytes(StandardCharsets.UTF_8));
    }

    private JsonNode read(byte[] response) {
        if (response.length == 0 || response.length > MAX_RESPONSE_BYTES) throw invalid();
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(response)).toString();
            JsonNode node = reader.readTree(text);
            if (node == null || !node.isObject()) throw invalid();
            return node;
        } catch (IOException rejected) {
            throw invalid();
        }
    }

    private String canonical(JsonNode node) {
        return new String(canonical.canonicalBytes(node), StandardCharsets.UTF_8);
    }

    private static void fields(JsonNode node, Set<String> expected) {
        if (node == null || !node.isObject() || node.size() != expected.size() || !expected.stream().allMatch(node::has)) {
            throw invalid();
        }
    }

    private static List<String> texts(JsonNode list, int max) {
        if (list == null || !list.isArray() || list.size() > max) throw invalid();
        var values = new ArrayList<String>(list.size());
        for (JsonNode value : list) {
            if (!value.isTextual() || value.textValue().isBlank()) throw invalid();
            values.add(value.textValue());
        }
        return List.copyOf(values);
    }

    private static void requireText(JsonNode node, String key, String expected) {
        if (!text(node, key).equals(expected)) throw invalid();
    }

    private static void requireOptionalText(JsonNode node, String key, String expected) {
        if (!Objects.equals(optionalText(node, key), expected)) throw invalid();
    }

    private static String optionalText(JsonNode node, String key) {
        return node.path(key).isNull() ? null : text(node, key);
    }

    private static String text(JsonNode node, String key) {
        var value = node.path(key);
        if (!value.isTextual() || value.textValue().isBlank()) throw invalid();
        return value.textValue();
    }

    static boolean positiveLong(String id) {
        try {
            TenantIngressFormats.positiveLong(id);
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean operationId(String id) {
        return positiveLong(id) || id.matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    }

    private static DdcTenantIngressException invalid() {
        return new DdcTenantIngressException(503, "TENANT_INGRESS_OWNER_RECEIPT_INVALID");
    }

    private record IdentityExpectationBO(String changeId, String originChangeId, String bindingCode, String revision,
            String requestDigest, String environment, String mode, String host, String authHost, String adminSubject,
            String tenantId, List<String> apps) { }

    public record IdentityReceiptBO(String identityTenantId, String adminSubject) { }

    record ClientsReceiptBO(String issuer, List<PublicClientBO> clients) {
        ClientsReceiptBO { clients = List.copyOf(clients); }
    }

    record PublicClientBO(String app, String registrationId, String clientId, String resource, String redirect,
            String popup, String embedded, List<String> scopes) {
        PublicClientBO { scopes = List.copyOf(scopes); }
    }
}
