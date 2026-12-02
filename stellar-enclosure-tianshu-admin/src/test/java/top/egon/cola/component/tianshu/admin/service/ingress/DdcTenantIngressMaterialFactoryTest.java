package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningConfiguration;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.EndpointBO;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.WorkbenchBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceTokenContext;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceOAuth2Client;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisionCommandFactoryTest.*;

class DdcTenantIngressMaterialFactoryTest {
    static final List<String> APPS = List.of("portal", "tianquan-jianshen", "tianshu", "yuheng");
    static final ObjectMapper MAPPER = new ObjectMapper();
    static final String ID = ADOPT_ID;
    static final String ISSUER = "https://auth-" + HOST;
    static final String APP_ORIGIN = "https://" + HOST;
    private final DdcTenantIngressProvisionCommandFactory commands = new DdcTenantIngressProvisionCommandFactory(MAPPER);
    private final TenantIngressMaterialCodec canonical = new TenantIngressMaterialCodec(MAPPER);
    private final DdcTenantIngressMaterialFactory materials = new DdcTenantIngressMaterialFactory(
            settings("https://127.0.0.1:12345"), MAPPER, new DdcTenantIngressOwnerReceiptCodec(MAPPER));

    @Test
    void realCodecAcceptsCompleteCanonicalMaterialForAllFourApps() {
        var tenant = tenant("Tenant configured", true, "create", APPS);
        var command = commands.current(document(tenant), tenant, "101", 1, null);
        var client = identity(command, "CLIENTS");
        JsonNode result = materials.prepared("1", document(tenant), tenant, Long.parseLong(ID), client.toString());
        assertThat(canonical.decode(result).identityTenantId()).isEqualTo(ID);
        assertThat(result.path("apps").size()).isEqualTo(5);
        assertThat(result.path("configs").size()).isEqualTo(4);
        assertThat(result.at("/configs/portal/portalManifest/tianquan-jianshen/displayName").asText()).isEqualTo("Jianshen");
        assertThat(result.at("/configs/portal/childBindings/tianquan-jianshen/url").asText()).isEqualTo(APP_ORIGIN + "/jianshen/");
        assertThat(result.at("/configs/yuheng/oauthConfig/workspaces/yuheng/0/jwksUri").asText())
                .isEqualTo(ISSUER + "/.well-known/jwks.json");
        assertThat(result.at("/configs/tianshu/oauthConfig/registrations/0/clientId").asText()).isEqualTo("owner-tianshu");
        assertThat(result.at("/issuerBindings/portal/audience").asText()).isEqualTo(APP_ORIGIN + "/portal/api");
        assertThat(canonical.digest(result)).isEqualTo(canonical.digest(materials.prepared(
                "1", document(tenant), tenant, Long.parseLong(ID), client.toString())));
        assertThat(result.toString()).doesNotContain("adminSubject", ADMIN, "sourceIssuer", "credential", "127.0.0.1");
    }

    @Test
    void disabledAndOmittedApplicationsKeepAFixedRouteInventoryWithoutExposingConfig() {
        var enabled = tenant("Legacy tenant", true, "adopt", List.of("portal"));
        var command = commands.current(document(enabled), enabled, "101", 1, null);
        JsonNode partial = materials.prepared("1", document(enabled), enabled, Long.parseLong(ID), identity(command, "CLIENTS").toString());
        var active = canonical.decode(partial);
        assertThat(active.apps().get("portal").enabled()).isTrue();
        assertThat(active.apps().get("yuheng").enabled()).isFalse();
        assertThat(partial.at("/configs/portal/portalManifest").isEmpty()).isTrue();
        var disabled = tenant("Legacy tenant", false, "adopt", List.of("portal"));
        JsonNode removed = materials.prepared("2", document(disabled), disabled, Long.parseLong(ID), null);
        canonical.decode(removed);
        assertThat(removed.path("configs").isEmpty()).isTrue();
        assertThat(removed.path("issuerBindings").isEmpty()).isTrue();
        removed.path("apps").forEach(app -> assertThat(app.path("enabled").asBoolean()).isFalse());
        assertThatThrownBy(() -> materials.prepared("2", document(disabled), disabled, 0, null))
                .isInstanceOf(DdcTenantIngressException.class);
    }

    @Test
    void rejectsWrongIdentityApplicationIssuerAndMalformedReceipts() {
        var tenant = tenant("Legacy tenant", true, "adopt", List.of("portal"));
        var command = commands.current(document(tenant), tenant, "101", 1, null);
        var proof = identity(command, "CLIENTS");
        assertThatThrownBy(() -> materials.prepared("1", document(tenant), tenant, 99, proof.toString()))
                .isInstanceOf(DdcTenantIngressException.class);
        assertThatThrownBy(() -> materials.prepared("1", document(tenant), tenant, Long.parseLong(ID),
                proof.deepCopy().put("issuer", "https://auth-other." + SUFFIX).toString()))
                .isInstanceOf(DdcTenantIngressException.class);
        assertThatThrownBy(() -> materials.prepared("1", document(tenant), tenant, Long.parseLong(ID),
                proof.deepCopy().put("clientSecret", "canary").toString())).isInstanceOf(DdcTenantIngressException.class);
        var badResource = proof.deepCopy();
        ((ObjectNode) badResource.at("/applications/0")).put("resource", "https://backend.stellar.svc.cluster.local/api");
        assertThatThrownBy(() -> materials.prepared("1", document(tenant), tenant, Long.parseLong(ID),
                badResource.toString())).isInstanceOf(DdcTenantIngressException.class);
        ((ObjectNode) badResource.at("/applications/0")).put("resource", "https://another." + SUFFIX + "/portal/api");
        assertThatThrownBy(() -> materials.prepared("1", document(tenant), tenant, Long.parseLong(ID),
                badResource.toString())).isInstanceOf(DdcTenantIngressException.class);
    }

    @Test
    void defaultsOffWithoutNetworkOrWorkbenchConfiguration() {
        new ApplicationContextRunner().withUserConfiguration(DdcTenantIngressProvisioningConfiguration.class)
                .withBean("jacksonObjectMapper", ObjectMapper.class, () -> MAPPER)
                .run(context -> {
                    assertThat(context).hasSingleBean(DdcTenantIngressProvisionCommandFactory.class);
                    assertThat(context).doesNotHaveBean(DdcTenantIngressProvisioningClient.class);
                    assertThat(context).doesNotHaveBean(DdcTenantIngressMaterialFactory.class);
                });
        assertThatThrownBy(() -> settings("http://anything.stellar.svc.cluster.local:18080"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bindsExactTenantAndPlatformOwnerSettingsOnlyWhenEnabled() {
        String prefix = DdcTenantIngressProvisioningProperties.PREFIX + ".";
        new ApplicationContextRunner().withUserConfiguration(DdcTenantIngressProvisioningConfiguration.class)
                .withBean("jacksonObjectMapper", ObjectMapper.class, () -> MAPPER)
                .withBean("idpServiceOAuth2Client", IdpServiceOAuth2Client.class, () -> mock(IdpServiceOAuth2Client.class))
                .withPropertyValues(
                        prefix + "enabled=true",
                        prefix + "identity-endpoint.url=https://identity.example.test" + DdcTenantIngressProvisioningProperties.IDENTITY_EXECUTE,
                        prefix + "identity-endpoint.registration-id=identity",
                        prefix + "identity-endpoint.app-id=tianshu",
                        prefix + "identity-endpoint.issuer=https://idp.example.test/tenants/88",
                        prefix + "identity-endpoint.audience=https://identity.example.test/api",
                        prefix + "identity-endpoint.context=TENANT",
                        prefix + "identity-endpoint.tenant-id=88",
                        prefix + "authorization-endpoint.url=https://authority.example.test" + DdcTenantIngressProvisioningProperties.AUTHORIZATION_EXECUTE,
                        prefix + "authorization-endpoint.registration-id=authority",
                        prefix + "authorization-endpoint.app-id=tianshu",
                        prefix + "authorization-endpoint.issuer=https://idp.example.test/platform",
                        prefix + "authorization-endpoint.audience=https://authority.example.test/api",
                        prefix + "authorization-endpoint.context=PLATFORM",
                        prefix + "portal-environment=test-ui",
                        prefix + "permission-namespace=published",
                        prefix + "permission-environment=test")
                .run(context -> {
                    assertThat(context).hasBean("ddcTenantIngressProvisioningClient");
                    assertThat(context).hasBean("ddcTenantIngressOwnerReceiptCodec");
                    assertThat(context).hasBean("ddcTenantIngressMaterialFactory");
                    var properties = context.getBean(DdcTenantIngressProvisioningProperties.class);
                    assertThat(properties.identityEndpoint().tenantId()).isEqualTo("88");
                    assertThat(properties.authorizationEndpoint().tenantId()).isNull();
                });
    }

    static DdcTenantIngressProvisioningProperties settings(String base) {
        return new DdcTenantIngressProvisioningProperties(true,
                endpoint(base, DdcTenantIngressProvisioningProperties.IDENTITY_EXECUTE, "identity"),
                endpoint(base, DdcTenantIngressProvisioningProperties.AUTHORIZATION_EXECUTE, "authority"),
                "test-ui", "published", "test", Map.of(
                "tianquan-jianshen", workbench("Jianshen"), "tianshu", workbench("Tianshu"), "yuheng", workbench("Yuheng")));
    }

    static ObjectNode identity(DdcTenantIngressProvisionCommandBO command, String step) {
        boolean clients = "CLIENTS".equals(step);
        boolean create = "create".equals(command.mode());
        boolean assigned = step != null || !create;
        var node = MAPPER.createObjectNode().put("outcome", step == null ? "VALIDATED" : "COMPLETED").put("step", step)
                .put("changeId", command.changeId()).put("originChangeId", command.originChangeId())
                .put("bindingCode", command.bindingCode()).put("desiredRevision", command.desiredRevision())
                .put("requestDigest", command.requestDigest()).put("environment", command.environment()).put("mode", command.mode())
                .put("identityTenantId", assigned ? ID : null).put("identityTenantCode", assigned ? (create ? CODE : "legacy-code") : null)
                .put("adminSubject", create ? command.initialAdminSubject() : null).put("tenantState", assigned ? "ACTIVE" : null)
                .put("identityState", create ? "ACTIVE" : null).put("membershipState", assigned && create ? "ACTIVE" : null)
                .put("issuer", clients ? ISSUER : null);
        var apps = node.putArray("applications");
        if (clients) command.applications().forEach(app -> {
            String shortCode = "tianquan-jianshen".equals(app) ? "jianshen" : app;
            String id = shortCode + "-path-v1";
            var registration = apps.addObject().put("app", app).put("registrationId", id).put("clientId", "owner-" + shortCode)
                    .put("resource", APP_ORIGIN + "/" + shortCode + "/api")
                    .put("redirectUri", APP_ORIGIN + "/" + shortCode + "/auth/oidc/callback/" + id)
                    .put("popupRedirectUri", "portal".equals(app) ? null : APP_ORIGIN + "/" + shortCode + "/auth/oidc/popup/" + id)
                    .put("embeddedPopupRedirectUri", "portal".equals(app) ? null : APP_ORIGIN + "/auth/oidc/child-popup/" + app + "/" + id);
            List.of("openid", "profile", app + ":entry").stream().sorted().forEach(registration.putArray("scopes")::add);
        });
        return node;
    }

    private static EndpointBO endpoint(String base, String path, String registration) {
        return new EndpointBO(URI.create(base + path), registration, "tianshu", URI.create("https://idp.example.test/platform"),
                URI.create("https://" + registration + ".example.test/api"), ServiceTokenContext.PLATFORM, null);
    }

    private static WorkbenchBO workbench(String display) {
        return new WorkbenchBO(display, "0.2.0", "workbench-1", ">=0.1.0 <1.0.0", List.of("capability:read"));
    }
}
