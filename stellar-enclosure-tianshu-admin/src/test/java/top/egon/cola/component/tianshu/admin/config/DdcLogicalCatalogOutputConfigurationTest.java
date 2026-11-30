package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.MDC;
import org.springframework.aop.Advisor;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authorization.method.AuthorizationInterceptorsOrder;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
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
import java.util.ArrayList;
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
import static org.mockito.Mockito.verifyNoInteractions;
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
class DdcLogicalCatalogOutputConfigurationTest {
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
    void allFourCatalogResponsesKeepTheirOriginalShapeWithTwoPolicyReadsEach() throws Exception {
        MockMvc mvc = mvc(false);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));
        when(queries.listApplications("biz-public", null)).thenReturn(Collections.nCopies(16, APPLICATION));
        when(queries.findBusiness("biz-public")).thenReturn(Optional.of(BUSINESS));
        when(queries.listBusinesses(null)).thenReturn(List.of(BUSINESS));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(header().string("Vary", "Authorization"))
                .andExpect(content().json(json.writeValueAsString(APPLICATION), org.springframework.test.json.JsonCompareMode.STRICT));
        assertThat(policyReads.getAndSet(0)).isEqualTo(2);
        mvc.perform(get(APPLICATIONS_PATH).param("businessId", "biz-public"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json(json.writeValueAsString(Collections.nCopies(16, APPLICATION)),
                        org.springframework.test.json.JsonCompareMode.STRICT));
        assertThat(policyReads.getAndSet(0)).isEqualTo(2);
        mvc.perform(get(BUSINESS_PATH).param("id", "biz-public"))
                .andExpect(status().isOk()).andExpect(content().json(json.writeValueAsString(BUSINESS)));
        assertThat(policyReads.getAndSet(0)).isEqualTo(2);
        mvc.perform(get(BUSINESSES_PATH)).andExpect(status().isOk())
                .andExpect(content().json(json.writeValueAsString(List.of(BUSINESS))));
        assertThat(policyReads.get()).isEqualTo(2);
    }

    @Test
    void compiledWriterStillOmitsAFieldWithoutReadPermission() throws Exception {
        MockMvc mvc = mvc(true);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value("app-public"))
                .andExpect(jsonPath("$.appName").doesNotExist());
        assertThat(policyReads.get()).isEqualTo(2);
    }

    @Test
    void finalRevocationDiscardsEveryCatalogByteAndKeepsTheNativeDenial() throws Exception {
        MockMvc mvc = mvc(false, TerminalChange.FIELD);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("TIANSHU_CATALOG_ACCESS_DENIED"))
                .andExpect(jsonPath("$.id").doesNotExist()).andExpect(jsonPath("$.appName").doesNotExist());
        assertThat(policyReads.get()).isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(value = TerminalChange.class, names = {"POLICY", "CATALOG", "SCOPE", "BINDING", "EXPIRED"})
    void changedOrExpiredTerminalPolicyDiscardsAllOutput(TerminalChange change) throws Exception {
        MockMvc mvc = mvc(false, change);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.id").doesNotExist());
        assertThat(policyReads.get()).isEqualTo(2);
    }

    @Test
    void methodDenialPreventsQueryAndASecondRequestDoesNotReuseTheFirstPolicy() throws Exception {
        MockMvc mvc = mvc(false, TerminalChange.DENY_FIRST_REQUEST);
        when(queries.findApplication("app-public")).thenReturn(Optional.of(APPLICATION));

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.id").doesNotExist());
        verifyNoInteractions(queries);
        assertThat(policyReads.get()).isEqualTo(1);

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value("app-public"));
        assertThat(policyReads.get()).isEqualTo(3);
    }

    @Test
    void replacingTheVerifiedIdentityInsideTheMethodDiscardsAllOutput() throws Exception {
        MockMvc mvc = mvc(false);
        when(queries.findApplication("app-public")).thenAnswer(call -> {
            SecurityContextHolder.getContext().setAuthentication(caller());
            return Optional.of(APPLICATION);
        });

        mvc.perform(get(APPLICATION_PATH).param("id", "app-public"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.errorCode").value("TIANSHU_CATALOG_UNAVAILABLE"))
                .andExpect(jsonPath("$.id").doesNotExist());
        assertThat(policyReads.get()).isEqualTo(1);
    }

    @Test
    void oversizedCatalogRemainsUncommittedAndUsesTheNativeUnavailableResponse() throws Exception {
        MockMvc mvc = mvc(false);
        var oversized = new DdcManagementApp("large", "biz-public", "catalog", "app-code", "x".repeat(1024 * 1024), true, true);
        when(queries.listApplications("biz-public", null)).thenReturn(Collections.nCopies(9, oversized));

        mvc.perform(get(APPLICATIONS_PATH).param("businessId", "biz-public"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.errorCode").value("TIANSHU_CATALOG_UNAVAILABLE"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsByteArray()).hasSizeLessThan(512));
        assertThat(policyReads.get()).isEqualTo(1);
    }

    @Test
    void pointMissAndUnrelatedMvcResponseStayOutsideTheProjection() throws Exception {
        MockMvc mvc = mvc(false);
        when(queries.findApplication("absent")).thenReturn(Optional.empty());

        mvc.perform(get(APPLICATION_PATH).param("id", "absent"))
                .andExpect(status().isNotFound()).andExpect(header().string(OUTCOME_HEADER, OUTCOME_NOT_FOUND))
                .andExpect(content().string(""));
        assertThat(policyReads.getAndSet(0)).isEqualTo(1);
        mvc.perform(get("/unrelated")).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("unchanged"));
        assertThat(policyReads.get()).isZero();
    }

    @Test
    void nonWebWorkerContextDoesNotInstallTheOutputAdvisor() {
        new ApplicationContextRunner().withUserConfiguration(DdcLogicalCatalogOutputConfiguration.class)
                .withPropertyValues("egon.cola.platform.tianquan.jianshen.enabled=true")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("ddcLogicalCatalogOutputAdvisor"));
    }

    @Test
    void servletContextWithoutCompiledAuthorizationDoesNotInstallTheOutputAdvisor() {
        new WebApplicationContextRunner().withUserConfiguration(DdcLogicalCatalogOutputConfiguration.class)
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("ddcLogicalCatalogOutputAdvisor"));
    }

    @Test
    void unrelatedServletSlicesCanStartWithoutTheCatalogOutputDependencies() {
        new WebApplicationContextRunner().withUserConfiguration(DdcLogicalCatalogOutputConfiguration.class)
                .withPropertyValues("egon.cola.platform.tianquan.jianshen.enabled=true")
                .run(context -> assertThat(context).hasNotFailed().hasBean("ddcLogicalCatalogOutputAdvisor")
                        .doesNotHaveBean(PermissionServiceOutputProjection.class).doesNotHaveBean(ObjectMapper.class));
    }

    @Test
    void servletContextRegistersTheOutputAdvisorAheadOfCompiledMethodAuthorization() {
        new WebApplicationContextRunner().withUserConfiguration(DdcLogicalCatalogOutputConfiguration.class, CatalogMethodSecurityFixture.class)
                .withPropertyValues("egon.cola.platform.tianquan.jianshen.enabled=true")
                .withBean(PermissionExecutionGuard.class, () -> mock(PermissionExecutionGuard.class))
                .withBean(DdcLogicalCatalogQueryService.class, () -> queries)
                .withBean(DdcLogicalCatalogController.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var catalog = (Advised) context.getBean(DdcLogicalCatalogController.class);
                    assertThat(catalog.getAdvisors()).containsSubsequence(
                            context.getBean("ddcLogicalCatalogOutputAdvisor", Advisor.class),
                            context.getBean("testCatalogMethodAuthorizationAdvisor", Advisor.class));
                });
    }

    private MockMvc mvc(boolean omitName) throws Exception {
        return mvc(omitName, TerminalChange.NONE);
    }

    private MockMvc mvc(boolean omitName, TerminalChange change) throws Exception {
        PermissionManifest manifest = compiledCatalog(omitName);
        var digests = new PermissionManifestCanonicalizer().digests(manifest);
        var binding = new RuntimePolicyBinding("tianshu-java", "1", ARTIFACT, digests.policyDigest(), digests.manifestDigest());
        Set<String> keys = manifest.resources().stream().map(PermissionManifest.ResourceDefinition::key).collect(Collectors.toSet());
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var registry = new PermissionPolicyRegistry(manifest, ARTIFACT, clock, List.of(CATALOG));
        Rbac3AuthorizationClient authority = mock(Rbac3AuthorizationClient.class);
        when(authority.fetchPolicy(eq("tianshu"), any(ServiceIdentityPrincipal.class))).thenAnswer(invocation -> {
            int count = policyReads.incrementAndGet();
            boolean finalRead = count == (change == TerminalChange.DENY_FIRST_REQUEST ? 3 : 2);
            if (finalRead) {
                assertThat(responseInFlight.isCommitted()).isFalse();
                assertThat(responseInFlight.getContentAsByteArray()).isEmpty();
            }
            return policy(binding, keys, change, count, finalRead);
        });
        var servicePolicy = new PermissionServicePolicyGuard(registry, authority, "tianshu", clock);
        var users = new CurrentRbac3User();
        var execution = new PermissionExecutionGuard(registry, users,
                new AuthorizationSnapshotLoader(authority, "tianshu", clock), servicePolicy);
        var fields = new PermissionJsonMapperFactory(users, SensitiveStrategyRegistry.defaults(), registry,
                new PermissionFieldBindingGuard(registry, users, servicePolicy));
        var projectionBeans = new StaticListableBeanFactory(Map.of("projection", new PermissionServiceOutputProjection(execution),
                "fields", fields, "jacksonObjectMapper", json));
        var output = new DdcLogicalCatalogOutputConfiguration().ddcLogicalCatalogOutputAdvisor(
                projectionBeans.getBeanProvider(PermissionServiceOutputProjection.class),
                projectionBeans.getBeanProvider(PermissionJsonMapperFactory.class),
                projectionBeans.getBeanProvider(ObjectMapper.class));
        var method = methodAuthorization(execution);
        List<Advisor> advisors = new ArrayList<>(List.of(method, output));
        AnnotationAwareOrderComparator.sort(advisors);
        var proxy = new ProxyFactory(new DdcLogicalCatalogController(queries));
        proxy.setProxyTargetClass(true);
        advisors.forEach(proxy::addAdvisor);
        return MockMvcBuilders.standaloneSetup(proxy.getProxy(), new UnrelatedController())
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

    private static AuthorizationManagerBeforeMethodInterceptor methodAuthorization(PermissionExecutionGuard execution) {
        var authorization = new Rbac3MethodAuthorizationManager(mock(AuthorizationService.class), execution);
        var interceptor = new AuthorizationManagerBeforeMethodInterceptor(new StaticMethodMatcherPointcut() {
            @Override public boolean matches(Method method, Class<?> targetClass) {
                return authorization.supports(method, targetClass);
            }
        }, authorization);
        interceptor.setOrder(AuthorizationInterceptorsOrder.PRE_AUTHORIZE.getOrder() + 1);
        return interceptor;
    }

    private static ServicePolicySnapshot policy(RuntimePolicyBinding binding, Set<String> keys, TerminalChange change,
            int count, boolean finalRead) {
        var activeKeys = new HashSet<>(keys);
        if (change == TerminalChange.DENY_FIRST_REQUEST && count == 1) {
            activeKeys.removeIf(key -> key.startsWith("tianshu.api.logicalCatalog."));
        }
        if (!finalRead) return new ServicePolicySnapshot(CATALOG, "1", "1", binding, activeKeys, NOW.plusSeconds(30));
        if (change == TerminalChange.FIELD) activeKeys.remove(APP_NAME_FIELD);
        var scope = change == TerminalChange.SCOPE
                ? new CatalogScope("11", "20", "xingyuan", "tianshu", "default", "test") : CATALOG;
        var producer = change == TerminalChange.BINDING
                ? new RuntimePolicyBinding(binding.producerId(), "2", "d".repeat(64), binding.policyDigest(), binding.manifestDigest()) : binding;
        return new ServicePolicySnapshot(scope, change == TerminalChange.CATALOG ? "2" : "1", change == TerminalChange.POLICY ? "2" : "1",
                producer, activeKeys, change == TerminalChange.EXPIRED ? NOW : NOW.plusSeconds(30));
    }

    private enum TerminalChange { NONE, FIELD, POLICY, CATALOG, SCOPE, BINDING, EXPIRED, DENY_FIRST_REQUEST }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(proxyTargetClass = true)
    static class CatalogMethodSecurityFixture {
        @Bean
        @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
        Advisor testCatalogMethodAuthorizationAdvisor(PermissionExecutionGuard execution) {
            return methodAuthorization(execution);
        }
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
