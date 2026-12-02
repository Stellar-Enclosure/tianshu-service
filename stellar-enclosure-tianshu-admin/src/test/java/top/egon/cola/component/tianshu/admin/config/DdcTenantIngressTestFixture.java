package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

public final class DdcTenantIngressTestFixture {
    public static final String HOST = "fixture-a.stellar.k8s.internal.egon.top";
    public static final String CONFIG_PATH = "/internal/public/tenant-ingress/config/portal.js";
    public static final Instant NOW = Instant.parse("2026-12-02T00:00:00Z");
    public static final String INSTANCE = "fixture-pod:00000000-0000-4000-8000-000000000001";
    public static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();
    public static final TenantIngressMaterialCodec CODEC = new TenantIngressMaterialCodec(MAPPER);

    private DdcTenantIngressTestFixture() {
    }

    public static DdcTenantIngressLeaseRowBO row(long revision, long bindingFence, long issueFence, boolean revoked) {
        var material = material(revision);
        return new DdcTenantIngressLeaseRowBO(HOST, 7L, revision, bindingFence, issueFence, revoked, "SERVING",
                CODEC.digest(material), new String(CODEC.canonicalBytes(material), StandardCharsets.UTF_8));
    }

    public static JsonNode material(long revision) {
        String json = """
                {
                  "identityTenantId": "7", "host": "@HOST@", "authHost": "auth-@HOST@", "revision": "@REV@",
                  "apps": [
                    {"appCode":"portal","enabled":true,"routes":["@CONFIG@"]},
                    {"appCode":"tianquan-shoubing","enabled":true,"routes":["/login"]}
                  ],
                  "configs": { "portal": {
                    "oauthConfig": {
                      "activeResource": "portal-path-v1",
                      "registrations": [{
                        "id":"portal-path-v1","tenantId":"7","issuer":"https://auth-@HOST@","clientId":"portal-fixture",
                        "resource":"https://@HOST@/portal/api","apiBaseUrl":"https://@HOST@/portal",
                        "scopes":["openid","portal:entry"],"authorizationEndpoint":"https://auth-@HOST@/oauth2/authorize",
                        "tokenEndpoint":"https://auth-@HOST@/oauth2/token","jwksUri":"https://auth-@HOST@/.well-known/jwks.json",
                        "redirectUri":"https://@HOST@/portal/auth/oidc/callback/portal-path-v1","browserBound":false
                      }]
                    },
                    "childBindings":{},"portalManifest":{},"portalEnvironment":"test <shown>&"
                  } },
                  "issuerBindings": { "portal": {
                    "issuer":"https://auth-@HOST@","audience":"https://@HOST@/portal/api","clientId":"portal-fixture"
                  } }
                }
                """.replace("@HOST@", HOST).replace("@REV@", Long.toString(revision)).replace("@CONFIG@", CONFIG_PATH);
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException invalid) {
            throw new AssertionError(invalid);
        }
    }
}
