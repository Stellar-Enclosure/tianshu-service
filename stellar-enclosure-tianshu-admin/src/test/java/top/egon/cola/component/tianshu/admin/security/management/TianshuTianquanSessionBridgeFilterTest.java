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

        java.util.concurrent.atomic.AtomicReference<Rbac3UserDetails> capturedUser = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<String> capturedAuthHeader = new java.util.concurrent.atomic.AtomicReference<>("UNSET");
        filter.doFilter(request, response, (req, res) -> {
            capturedAuthHeader.set(((jakarta.servlet.http.HttpServletRequest) req).getHeader(HttpHeaders.AUTHORIZATION));
            var auth = SecurityContextHolder.getContext().getAuthentication();
            assertThat(auth).isNotNull();
            assertThat(auth.isAuthenticated()).isTrue();
            Rbac3UserDetails user = (Rbac3UserDetails) auth.getPrincipal();
            capturedUser.set(user);
            // Simulate SingleFlightSnapshotLoader fetching on a worker thread where SecurityContextHolder is empty
            var workerSnapshot = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try {
                    return wrapped.fetch("tianshu", user.identity());
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            }).join();
            assertThat(workerSnapshot).isSameAs(user.snapshot());
            registry.requireActive(workerSnapshot, "tianshu.api.biz.page");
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
}
