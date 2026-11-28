package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.slf4j.MDC;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.common.desensitize.strategy.SensitiveStrategyRegistry;
import top.egon.cola.component.tianshu.admin.controller.metadata.DdcLogicalCatalogController;
import top.egon.cola.component.tianshu.admin.security.management.DdcLogicalCatalogSecurityConfiguration;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.service.metadata.DdcLogicalCatalogQueryService;
import top.egon.cola.component.tianshu.model.management.DdcManagementApp;
import top.egon.cola.component.tianshu.model.management.DdcManagementBiz;
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.RuntimePolicyBinding;
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.ServicePolicySnapshot;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.CatalogScope;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifestCanonicalizer;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifestReader;
import top.egon.cola.platform.tianquan.jianshen.starter.authorization.AuthorizationService;
import top.egon.cola.platform.tianquan.jianshen.starter.cache.AuthorizationSnapshotLoader;
import top.egon.cola.platform.tianquan.jianshen.starter.client.Rbac3AuthorizationClient;
import top.egon.cola.platform.tianquan.jianshen.starter.field.PermissionFieldBindingGuard;
import top.egon.cola.platform.tianquan.jianshen.starter.field.PermissionJsonMapperFactory;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionGuard;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionPolicyRegistry;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionServiceOutputProjection;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionServicePolicyGuard;
import top.egon.cola.platform.tianquan.jianshen.starter.security.CurrentRbac3User;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3MethodAuthorizationManager;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceIdentityPrincipal;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpAuthenticationToken;
import top.egon.cola.platform.tianquan.shoubing.starter.security.domain.TokenAuditProofBO;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract.APPLICATIONS_PATH;
import static top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract.APPLICATION_PATH;
import static top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract.BUSINESSES_PATH;
import static top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract.BUSINESS_PATH;
import static top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract.OUTCOME_HEADER;
import static top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract.OUTCOME_NOT_FOUND;
import static top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract.SCOPE;

/** Real MVC and compiled fields from both permission-producer modules. */
@EnabledIfSystemProperty(named = "permission.producer.enabled", matches = "true")
class DdcLogicalCatalogOutputAdviceTest {
    private static final String APP_NAME_FIELD = "tianshu.field.DdcManagementApp.appName";
    private static final String ARTIFACT = "a".repeat(64);
    private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");
    private static final CatalogScope CATALOG = new CatalogScope("10", "20", "xingyuan", "tianshu", "default", "test");
    private static final URI ISSUER = URI.create("https://identity.example.test/tenants/20");
    private static final URI RESOURCE = URI.create("https://tianshu.example.test/api");
    private static final DdcManagementApp APPLICATION = new DdcManagementApp(
            "app-public", "biz-public", "catalog", "app-code", "天枢 \"目录\"\n", true, false);
    private static final DdcManagementBiz BUSINESS = new DdcManagementBiz("biz-public", "catalog", "目录", false);
    private final DdcLogicalCatalogQueryService queries = mock(DdcLogicalCatalogQueryService.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final AtomicInteger policyReads = new AtomicInteger();
    private MockHttpServletResponse responseInFlight;

    @Test
    void allFourCatalogResponsesKeepTheirOriginalShapeWithThreePolicyReadsEach() throws Exception {
        MockMvc mvc = mvc(false, false);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));
        when(queries.listApplications("biz-public", null)).thenReturn(Collections.nCopies(16, APPLICATION));
        when(queries.findBusiness("biz-public")).thenReturn(Optional.of(BUSINESS));
        when(queries.listBusinesses(null)).thenReturn(List.of(BUSINESS));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(header().string("Vary", "Authorization"))
                .andExpect(content().json(json.writeValueAsString(APPLICATION), org.springframework.test.json.JsonCompareMode.STRICT));
        assertThat(policyReads.getAndSet(0)).isEqualTo(3);
        mvc.perform(get(APPLICATIONS_PATH).param("businessId", "biz-public"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json(json.writeValueAsString(Collections.nCopies(16, APPLICATION)),
                        org.springframework.test.json.JsonCompareMode.STRICT));
        assertThat(policyReads.getAndSet(0)).isEqualTo(3);
        mvc.perform(get(BUSINESS_PATH).param("id", "biz-public"))
                .andExpect(status().isOk()).andExpect(content().json(json.writeValueAsString(BUSINESS)));
        assertThat(policyReads.getAndSet(0)).isEqualTo(3);
        mvc.perform(get(BUSINESSES_PATH)).andExpect(status().isOk())
                .andExpect(content().json(json.writeValueAsString(List.of(BUSINESS))));
        assertThat(policyReads.get()).isEqualTo(3);
    }

    @Test
    void compiledWriterStillOmitsAFieldWithoutReadPermission() throws Exception {
        MockMvc mvc = mvc(true, false);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value("app-public"))
                .andExpect(jsonPath("$.appName").doesNotExist());
        assertThat(policyReads.get()).isEqualTo(3);
    }

    @Test
    void finalRevocationDiscardsEveryCatalogByteAndKeepsTheNativeDenial() throws Exception {
        MockMvc mvc = mvc(false, true);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("TIANSHU_CATALOG_ACCESS_DENIED"))
                .andExpect(jsonPath("$.id").doesNotExist()).andExpect(jsonPath("$.appName").doesNotExist());
        assertThat(policyReads.get()).isEqualTo(3);
    }

    @Test
    void oversizedCatalogRemainsUncommittedAndUsesTheNativeUnavailableResponse() throws Exception {
        MockMvc mvc = mvc(false, false);
        var oversized = new DdcManagementApp("large", "biz-public", "catalog", "app-code", "x".repeat(1024 * 1024), true, true);
        when(queries.listApplications("biz-public", null)).thenReturn(Collections.nCopies(9, oversized));

        mvc.perform(get(APPLICATIONS_PATH).param("businessId", "biz-public"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.errorCode").value("TIANSHU_CATALOG_UNAVAILABLE"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsByteArray()).hasSizeLessThan(512));
        assertThat(policyReads.get()).isEqualTo(2);
    }

    @Test
    void pointMissAndUnrelatedMvcResponseStayOutsideTheProjection() throws Exception {
        MockMvc mvc = mvc(false, false);
        when(queries.findApplication("absent")).thenReturn(Optional.empty());

        mvc.perform(get(APPLICATION_PATH).param("id", "absent"))
                .andExpect(status().isNotFound()).andExpect(header().string(OUTCOME_HEADER, OUTCOME_NOT_FOUND))
                .andExpect(content().string(""));
        assertThat(policyReads.getAndSet(0)).isEqualTo(1);
        mvc.perform(get("/unrelated")).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("unchanged"));
        assertThat(policyReads.get()).isZero();
    }

    @Test
    void nonWebWorkerContextDoesNotInstallTheMvcAdvice() {
        new ApplicationContextRunner().withUserConfiguration(DdcLogicalCatalogOutputAdvice.class)
                .withPropertyValues("egon.cola.platform.tianquan.jianshen.enabled=true")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(DdcLogicalCatalogOutputAdvice.class));
    }

    @Test
    void servletContextWithoutCompiledAuthorizationDoesNotInstallTheMvcAdvice() {
        new WebApplicationContextRunner().withUserConfiguration(DdcLogicalCatalogOutputAdvice.class)
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(DdcLogicalCatalogOutputAdvice.class));
    }

    @Test
    void unrelatedServletSlicesCanStartWithoutTheCatalogOutputDependencies() {
        new WebApplicationContextRunner().withUserConfiguration(DdcLogicalCatalogOutputAdvice.class)
                .withPropertyValues("egon.cola.platform.tianquan.jianshen.enabled=true")
                .withBean(PermissionExecutionGuard.class, () -> mock(PermissionExecutionGuard.class))
                .withBean(PermissionJsonMapperFactory.class, () -> mock(PermissionJsonMapperFactory.class))
                .run(context -> assertThat(context).hasNotFailed().hasSingleBean(DdcLogicalCatalogOutputAdvice.class)
                        .doesNotHaveBean(PermissionServiceOutputProjection.class).doesNotHaveBean(ObjectMapper.class));
    }

    private MockMvc mvc(boolean omitName, boolean revokeAtFence) throws Exception {
        PermissionManifest manifest = compiledCatalog(omitName);
        var digests = new PermissionManifestCanonicalizer().digests(manifest);
        var binding = new RuntimePolicyBinding("tianshu-java", "1", ARTIFACT, digests.policyDigest(), digests.manifestDigest());
        Set<String> keys = manifest.resources().stream().map(PermissionManifest.ResourceDefinition::key).collect(Collectors.toSet());
        Set<String> revoked = new HashSet<>(keys);
        revoked.remove(APP_NAME_FIELD);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var registry = new PermissionPolicyRegistry(manifest, ARTIFACT, clock, List.of(CATALOG));
        Rbac3AuthorizationClient authority = mock(Rbac3AuthorizationClient.class);
        when(authority.fetchPolicy(eq("tianshu"), any(ServiceIdentityPrincipal.class))).thenAnswer(invocation -> {
            boolean finalRead = policyReads.incrementAndGet() == 3;
            if (finalRead) {
                assertThat(responseInFlight.isCommitted()).isFalse();
                assertThat(responseInFlight.getContentAsByteArray()).isEmpty();
            }
            return new ServicePolicySnapshot(CATALOG, "1", "1", binding,
                    finalRead && revokeAtFence ? revoked : keys, NOW.plusSeconds(30));
        });
        var servicePolicy = new PermissionServicePolicyGuard(registry, authority, "tianshu", clock);
        var users = new CurrentRbac3User();
        var execution = new PermissionExecutionGuard(registry, users,
                new AuthorizationSnapshotLoader(authority, "tianshu", clock), servicePolicy);
        var fields = new PermissionJsonMapperFactory(users, SensitiveStrategyRegistry.defaults(), registry,
                new PermissionFieldBindingGuard(registry, users, servicePolicy));
        var projectionBeans = new StaticListableBeanFactory(Map.of("projection", new PermissionServiceOutputProjection(execution),
                "jacksonObjectMapper", json));
        var advice = new DdcLogicalCatalogOutputAdvice(projectionBeans.getBeanProvider(PermissionServiceOutputProjection.class),
                execution, fields, projectionBeans.getBeanProvider(ObjectMapper.class));
        var authorization = new Rbac3MethodAuthorizationManager(mock(AuthorizationService.class), execution);
        var proxy = new ProxyFactory(new DdcLogicalCatalogController(queries));
        proxy.setProxyTargetClass(true);
        proxy.addAdvisor(new AuthorizationManagerBeforeMethodInterceptor(new StaticMethodMatcherPointcut() {
            @Override public boolean matches(Method method, Class<?> targetClass) {
                return authorization.supports(method, targetClass);
            }
        }, authorization));
        return MockMvcBuilders.standaloneSetup(proxy.getProxy(), new UnrelatedController())
                .setControllerAdvice(advice)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(fields.forTransport(json)))
                .addFilters((request, response, chain) -> {
                    responseInFlight = (MockHttpServletResponse) response;
                    request.setAttribute(DdcLogicalCatalogSecurityConfiguration.TRUSTED_TENANT_ATTRIBUTE,
                            new DdcTenantContextDTO(20L, "20", "service:fixture"));
                    SecurityContextHolder.getContext().setAuthentication(caller());
                    try (var tenant = MDC.putCloseable("tenantId", "20"); var actor = MDC.putCloseable("userId", "service:fixture")) {
                        chain.doFilter(request, response);
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }).build();
    }

    private PermissionManifest compiledCatalog(boolean omitName) throws IOException {
        var admin = fragment(Path.of("target/classes"));
        var starter = fragment(Path.of("../stellar-enclosure-tianshu-starter/target/classes"));
        var resources = Stream.concat(admin.resources().stream(), starter.resources().stream())
                .filter(value -> value.key().startsWith("tianshu.api.logicalCatalog.")
                        || value.key().startsWith("tianshu.field.DdcManagementApp.")
                        || value.key().startsWith("tianshu.field.DdcManagementBiz."))
                .map(value -> omitName && APP_NAME_FIELD.equals(value.key()) ? writeOnly(value) : value)
                .toList();
        assertThat(resources).hasSize(15);
        var fragment = admin.producer();
        var full = new PermissionManifest.Producer(fragment.id(), fragment.kind(), PermissionManifest.SnapshotMode.FULL,
                fragment.ownedKeyPrefixes(), fragment.expectedModules(), fragment.expectedModules(), false);
        return new PermissionManifest(admin.schemaVersion(), admin.application(), full, admin.artifact(),
                List.of(), List.of(SCOPE), resources, List.of(), List.of());
    }

    private PermissionManifest fragment(Path classes) throws IOException {
        try (var stream = Files.newInputStream(classes.resolve("META-INF/permissions/fragment-v1.json"))) {
            return new PermissionManifestReader().read(json.readValue(stream, new TypeReference<Map<String, Object>>() { }));
        }
    }

    private static PermissionManifest.ResourceDefinition writeOnly(PermissionManifest.ResourceDefinition field) {
        var noRead = new PermissionManifest.FieldPolicy(field.fieldPolicy().valueType(), null, null, field.fieldPolicy().plainRead(), null);
        return new PermissionManifest.ResourceDefinition(field.key(), field.type(), field.target(), field.access(), field.requirement(),
                noRead, field.allowedPrincipals(), field.oauthScopes(), field.i18n(), field.lifecycle());
    }

    private static IdpAuthenticationToken caller() {
        var service = new ServiceIdentityPrincipal("catalog-client", "20", "catalog-client", "fixture-jti", RESOURCE, 1L,
                Set.of(SCOPE), "xingyuan", "tianquan-jianshen", "test", "fixture", NOW.minusSeconds(5), NOW.plusSeconds(60));
        var token = new IdpAuthenticationToken(service, List.of(), ISSUER);
        token.setDetails(new TokenAuditProofBO(ISSUER, RESOURCE, null, "b".repeat(64), "c".repeat(64)));
        return token;
    }

    @RestController
    static class UnrelatedController {
        @GetMapping("/unrelated")
        Map<String, String> output() {
            return Map.of("message", "unchanged");
        }
    }
}
