package top.egon.cola.component.tianshu.admin.security.management;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingActor;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingActorResolver;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.CatalogScope;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionPolicyRegistry;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;

import java.time.Clock;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TianshuTianquanSessionBridgeFilterTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bridgesOpaqueTianquanTokenWithMatchingTenantCatalogScope() throws Exception {
        CatalogScope configuredScope = new CatalogScope("81000001", "119667689788309504", "xingyuan", "tianshu", "default", "test");
        PermissionPolicyRegistry registry = PermissionPolicyRegistry.load(
                new ObjectMapper().findAndRegisterModules(),
                "",
                Clock.systemUTC(),
                List.of(configuredScope),
                Set.of(),
                Set.of(),
                false);
        registry.registerRuntimeResource(new top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest.ResourceDefinition(
                "tianshu.api.biz.page",
                top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType.API,
                java.util.Map.of("runtimeKey", "tianshu.api.biz.page"),
                top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceAccess.PROTECTED,
                new top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionRequirement(
                        top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionMode.ALL,
                        List.of("TIANSHU_READ")),
                null,
                List.of(top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest.PrincipalType.USER),
                List.of(),
                new top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest.I18nReference("tianshu.permissions", "api.biz.page"),
                top.egon.cola.platform.tianquan.jianshen.contract.permission.DefinitionLifecycle.ACTIVE));
        TianshuModelingActorResolver resolver = req ->
                new TianshuModelingActor(1L, "control", true, 1001L, "stellar-tester", Set.of("tianshu"));

        TianshuTianquanSessionBridgeFilter filter = new TianshuTianquanSessionBridgeFilter(resolver, registry);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/tianshu/bizs/page");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer tq_opaque_test_token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        var bpp = DdcAdminSecurityConfiguration.tianquanSessionRbac3ClientPostProcessor();
        assertThat(bpp.getOrder()).isEqualTo(org.springframework.core.Ordered.HIGHEST_PRECEDENCE);
        top.egon.cola.platform.tianquan.jianshen.starter.client.Rbac3AuthorizationClient failingDelegate =
                (sys, id) -> { throw new AssertionError("Should not invoke legacy jianshen HTTP client for Tianquan session"); };
        var wrapped = (top.egon.cola.platform.tianquan.jianshen.starter.client.Rbac3AuthorizationClient)
                bpp.postProcessAfterInitialization(failingDelegate, "tenantAwareRbac3AuthorizationClient");
        var loader = new top.egon.cola.platform.tianquan.jianshen.starter.cache.SingleFlightSnapshotLoader(
                wrapped, "tianshu", java.time.Duration.ofSeconds(10), 100, Clock.systemUTC());
        var guard = new top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionGuard(
                registry, new top.egon.cola.platform.tianquan.jianshen.starter.security.CurrentRbac3User(), loader);

        java.util.concurrent.atomic.AtomicReference<Rbac3UserDetails> capturedUser = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<String> capturedAuthHeader = new java.util.concurrent.atomic.AtomicReference<>("UNSET");
        filter.doFilter(request, response, (req, res) -> {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes((jakarta.servlet.http.HttpServletRequest) req));
            try {
                capturedAuthHeader.set(((jakarta.servlet.http.HttpServletRequest) req).getHeader(HttpHeaders.AUTHORIZATION));
                var auth = SecurityContextHolder.getContext().getAuthentication();
                assertThat(auth).isNotNull();
                assertThat(auth.isAuthenticated()).isTrue();
                Rbac3UserDetails user = (Rbac3UserDetails) auth.getPrincipal();
                capturedUser.set(user);
                // Exercise the EXACT runtime SingleFlightSnapshotLoader.load(identity) + PermissionExecutionGuard.require path
                var loadedSnapshot = loader.load(user.identity());
                assertThat(loadedSnapshot).isSameAs(user.snapshot());
                registry.requireActive(loadedSnapshot, "tianshu.api.biz.page");
                var authorizedUser = guard.require("tianshu.api.biz.page");
                assertThat(authorizedUser.tenantId()).isEqualTo("1");
            } finally {
                org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
            }
        });

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(capturedAuthHeader.get()).isNull();
        Rbac3UserDetails user = capturedUser.get();
        assertThat(user).isNotNull();
        assertThat(user.tenantId()).isEqualTo("1");
        assertThat(user.identitySub()).isEqualTo("stellar-tester");
        assertThat(user.snapshot().permissionSnapshot().catalogScope().tenantId()).isEqualTo("1");
        assertThat(user.snapshot().permissionSnapshot().catalogScope().catalogScopeId()).isEqualTo("81000001");
        // Verify cleaned up after filter finishes
        assertThat(TianshuTianquanSessionBridgeFilter.getBridgedSnapshot(user.identity().tokenId())).isNull();
    }

    @Test
    void verifiesTianquanUserJwtLocallyViaSessionStoreWithoutHttpCallback() throws Exception {
        var kpGen = java.security.KeyPairGenerator.getInstance("RSA");
        kpGen.initialize(2048);
        var kp = kpGen.generateKeyPair();
        var pub = (java.security.interfaces.RSAPublicKey) kp.getPublic();
        var priv = (java.security.interfaces.RSAPrivateKey) kp.getPrivate();

        var props = new top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties();
        props.setIssuer("https://tianquan.stellar.internal");
        var sessionStore = new top.egon.cola.platform.tianquan.auth.starter.InMemoryTianquanSessionStore();
        var verifier = new top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier(
                props, sessionStore, () -> java.util.Map.of("kid-1", pub), Clock.systemUTC());

        java.time.Instant now = java.time.Instant.now();
        sessionStore.saveSession(1L, 1001L, "web",
                new top.egon.cola.platform.tianquan.auth.starter.TianquanSessionRecordVO(
                        "sid-t1", "at-t1", null, 0L, "rt-t1", null, 0L,
                        now.plusSeconds(900).toString(), now.plusSeconds(86400).toString(), now.toString(),
                        "127.0.0.1", "Test", "control", "stellar-tester", true, 10L, 1L),
                86400L);

        var userJwt = new com.nimbusds.jwt.SignedJWT(
                new com.nimbusds.jose.JWSHeader.Builder(com.nimbusds.jose.JWSAlgorithm.RS256)
                        .keyID("kid-1").type(new com.nimbusds.jose.JOSEObjectType("at+jwt")).build(),
                new com.nimbusds.jwt.JWTClaimsSet.Builder()
                        .issuer("https://tianquan.stellar.internal")
                        .subject("1001")
                        .jwtID("at-t1")
                        .issueTime(java.util.Date.from(now))
                        .expirationTime(java.util.Date.from(now.plusSeconds(900)))
                        .claim("sub_type", "USER")
                        .claim("tid", 1L)
                        .claim("tcode", "control")
                        .claim("ch", "web")
                        .claim("sid", "sid-t1")
                        .claim("uname", "stellar-tester")
                        .claim("sa", true)
                        .build());
        userJwt.sign(new com.nimbusds.jose.crypto.RSASSASigner(priv));

        TianshuModelingActorResolver failingResolver = req -> {
            throw new AssertionError("HTTP actorResolver must NOT be invoked for Tianquan JWT");
        };
        TianshuTianquanSessionBridgeFilter filter = new TianshuTianquanSessionBridgeFilter(
                failingResolver, null, verifier);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/tianshu/bizs/page");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + userJwt.serialize());
        MockHttpServletResponse res = new MockHttpServletResponse();
        java.util.concurrent.atomic.AtomicReference<Rbac3UserDetails> seen = new java.util.concurrent.atomic.AtomicReference<>();
        filter.doFilter(req, res, (innerReq, innerRes) ->
                seen.set((Rbac3UserDetails) SecurityContextHolder.getContext().getAuthentication().getPrincipal()));
        assertThat(res.getStatus()).isEqualTo(200);
        assertThat(seen.get().identitySub()).isEqualTo("stellar-tester");
    }
}
