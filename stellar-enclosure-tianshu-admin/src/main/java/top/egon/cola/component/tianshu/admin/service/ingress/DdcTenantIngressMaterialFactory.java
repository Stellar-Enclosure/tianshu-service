package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressOwnerReceiptCodec.PublicClientBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressFormats;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

/** Builds the complete public read model from verified owner receipts and fixed application routes. */
@Slf4j
public class DdcTenantIngressMaterialFactory {
    private static final String AUTH_APP = "tianquan-shoubing";
    private static final String PORTAL = "portal";
    private static final String YUHENG = "yuheng";
    private static final Map<String, String> SHORT_CODES = Map.of(PORTAL, PORTAL, "tianquan-jianshen", "jianshen",
            AUTH_APP, "", "tianshu", "tianshu", YUHENG, YUHENG);

    private final DdcTenantIngressProvisioningProperties properties;
    private final ObjectMapper mapper;
    private final DdcTenantIngressOwnerReceiptCodec receipts;
    private final TenantIngressMaterialCodec materialCodec;
    private final List<AppProfileBO> profile;

    public DdcTenantIngressMaterialFactory(DdcTenantIngressProvisioningProperties properties, ObjectMapper mapper,
            DdcTenantIngressOwnerReceiptCodec receipts) {
        this.properties = properties;
        this.mapper = mapper;
        this.receipts = receipts;
        this.materialCodec = new TenantIngressMaterialCodec(mapper);
        this.profile = loadProfile(mapper);
    }

    public JsonNode prepared(String revision, DdcTenantIngressDocumentBO document, TenantBO tenant,
            long verifiedIdentityTenantId, String clientReceiptJson) {
        String id = Long.toString(verifiedIdentityTenantId);
        String host = tenant.hostname();
        var provisioning = tenant.provisioning();
        if (!DdcTenantIngressOwnerReceiptCodec.positiveLong(revision) || verifiedIdentityTenantId <= 0
                || !TenantIngressFormats.appHost(host) || !host.equals(tenant.code() + "." + document.domainSuffix())
                || !document.tenants().contains(tenant)
                || "adopt".equals(provisioning.mode()) && !id.equals(provisioning.identityTenantId())) {
            throw invalid();
        }
        String authHost = "auth-" + host;
        var applications = tenant.enabled() ? tenant.applications().stream().sorted().toList() : List.<String>of();
        if (!SHORT_CODES.keySet().containsAll(applications) || applications.contains(AUTH_APP)
                || applications.stream().distinct().count() != applications.size()
                || tenant.enabled() && applications.isEmpty()) {
            throw invalid();
        }

        var material = mapper.createObjectNode().put("identityTenantId", id).put("host", host).put("authHost", authHost)
                .put("revision", revision);
        var apps = material.putArray("apps");
        for (var app : profile) {
            boolean enabled = tenant.enabled() && (app.code().equals(AUTH_APP) || applications.contains(app.code()));
            app.routes().forEach(apps.addObject().put("appCode", app.code()).put("enabled", enabled).putArray("routes")::add);
        }
        var configs = material.putObject("configs");
        var bindings = material.putObject("issuerBindings");
        if (tenant.enabled()) {
            var clientReceipt = receipts.clients(clientReceiptJson, tenant.code(), revision, document.digest(), document.environment(),
                    provisioning.mode(), host, authHost, provisioning.initialAdminSubject(), id, applications);
            var clients = clientReceipt.clients();
            for (var client : clients) {
                configs.set(client.app(), config(client, clients, id, clientReceipt.issuer(), "https://" + host));
                bindings.putObject(client.app()).put("issuer", clientReceipt.issuer()).put("audience", client.resource())
                        .put("clientId", client.clientId());
            }
        }
        try {
            materialCodec.decode(material);
            return mapper.readTree(materialCodec.canonicalBytes(material));
        } catch (IOException | IllegalArgumentException rejected) {
            throw invalid();
        }
    }

    private ObjectNode config(PublicClientBO client, List<PublicClientBO> clients, String id, String issuer, String origin) {
        String app = client.app();
        String api = appUrl(origin, app);
        var config = mapper.createObjectNode();
        var oauth = config.putObject("oauthConfig").put("activeResource", client.registrationId());
        var registration = registration(client, id, issuer, api);
        if (PORTAL.equals(app)) {
            oauth.putArray("registrations").add(registration);
            config.put("portalEnvironment", properties.portalEnvironment());
            addChildren(config.putObject("childBindings"), config.putObject("portalManifest"), clients, origin);
            return config;
        }
        config.put("permissionNamespace", properties.permissionNamespace()).put("permissionEnvironment", properties.permissionEnvironment());
        oauth.put("webOrigin", origin).put("embeddedOrigin", origin);
        if (YUHENG.equals(app)) {
            oauth.put("tianshuConsoleUrl", appUrl(origin, "tianshu") + "/");
            oauth.putObject("workspaces").putArray(YUHENG).add(registration);
        } else {
            oauth.put("resource", client.resource()).put("apiBaseUrl", api);
            oauth.putArray("registrations").add(registration);
        }
        return config;
    }

    private ObjectNode registration(PublicClientBO client, String id, String issuer, String api) {
        var node = mapper.createObjectNode().put("id", client.registrationId()).put("tenantId", id).put("issuer", issuer)
                .put("clientId", client.clientId()).put("resource", client.resource()).put("apiBaseUrl", api)
                .put("authorizationEndpoint", issuer + "/oauth2/authorize").put("tokenEndpoint", issuer + "/oauth2/token")
                .put("jwksUri", issuer + "/.well-known/jwks.json").put("redirectUri", client.redirect()).put("browserBound", false);
        client.scopes().forEach(node.putArray("scopes")::add);
        if (!PORTAL.equals(client.app())) {
            node.put("popupRedirectUri", client.popup()).put("embeddedPopupRedirectUri", client.embedded());
        }
        return node;
    }

    private void addChildren(ObjectNode bindings, ObjectNode manifest, List<PublicClientBO> clients, String origin) {
        for (var client : clients) {
            String app = client.app();
            if (PORTAL.equals(app)) continue;
            var workbench = properties.workbenches().get(app);
            if (workbench == null) throw invalid();
            String url = appUrl(origin, app) + "/";
            var binding = bindings.putObject(app).put("resource", client.resource()).put("url", url).put("standaloneUrl", url);
            var entry = binding.deepCopy().put("key", app).put("displayName", workbench.displayName())
                    .put("version", workbench.version()).put("contractVersion", workbench.contractVersion())
                    .put("compatibleHostRange", workbench.compatibleHostRange());
            workbench.requiredCapabilities().stream().sorted().forEach(entry.putArray("requiredCapabilities")::add);
            manifest.set(app, entry);
        }
    }

    private static String appUrl(String origin, String app) {
        return origin + "/" + SHORT_CODES.get(app);
    }

    private static List<AppProfileBO> loadProfile(ObjectMapper mapper) {
        var reader = mapper.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        try (var input = new ClassPathResource("tenant-ingress/application-profile.json").getInputStream()) {
            var root = reader.readTree(input);
            if (root == null || !root.isArray() || root.size() != SHORT_CODES.size()) throw invalidProfile();
            var profiles = new ArrayList<AppProfileBO>(root.size());
            var appCodes = SHORT_CODES.keySet().stream().sorted().toList();
            for (var row : root) {
                String code = appCodes.get(profiles.size());
                if (!row.isObject() || row.size() != 3 || !code.equals(row.path("appCode").textValue())
                        || !SHORT_CODES.get(code).equals(row.path("shortCode").textValue())) {
                    throw invalidProfile();
                }
                profiles.add(new AppProfileBO(code, profileRoutes(row.path("routes"))));
            }
            return List.copyOf(profiles);
        } catch (IOException rejected) {
            throw invalidProfile();
        }
    }

    private static List<String> profileRoutes(JsonNode node) {
        if (!node.isArray() || node.isEmpty()) throw invalidProfile();
        var routes = new ArrayList<String>(node.size());
        for (var route : node) {
            if (!route.isTextual() || !route.textValue().startsWith("/")) throw invalidProfile();
            routes.add(route.textValue());
        }
        if (!routes.equals(routes.stream().distinct().sorted().toList())) throw invalidProfile();
        return List.copyOf(routes);
    }

    private static DdcTenantIngressException invalid() {
        return new DdcTenantIngressException(503, "TENANT_INGRESS_MATERIAL_INVALID");
    }

    private static IllegalStateException invalidProfile() {
        return new IllegalStateException("Invalid tenant ingress application profile");
    }

    private record AppProfileBO(String code, List<String> routes) { }
}
