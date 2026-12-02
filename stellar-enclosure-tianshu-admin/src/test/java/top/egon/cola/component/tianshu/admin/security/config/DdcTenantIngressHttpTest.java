package top.egon.cola.component.tianshu.admin.security.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressExceptionAdvice;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressControlProperties;
import top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressConfigController;
import top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressLeaseController;
import top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressRoutePublicationController;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ReportResult;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ResolveResult;
import top.egon.cola.component.tianshu.admin.security.management.DdcAdminAuthenticationEntryPoint;
import top.egon.cola.component.tianshu.admin.service.config.DdcTenantIngressLeaseService;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressRoutePublicationService;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceIdentityPrincipal;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceTokenContext;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressContextFilter;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressErrorWriter;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressProperties;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressReceiverEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotLeaseStore;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotStateEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressTransportVO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseEntryDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseRequestDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseResponseDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.security.AccessTokenVerification;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpEndpointAuthenticationPolicy;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpObservedVerificationComponent;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpSecurityObservationFilter;
import top.egon.cola.platform.tianquan.shoubing.starter.security.ServiceAccessTokenVerifier;
import top.egon.cola.platform.tianquan.shoubing.starter.security.UserAccessTokenVerifier;
import top.egon.cola.platform.tianquan.shoubing.starter.security.domain.TokenAuditProofBO;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.*;
import static top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressLeaseController.PATH;
import static top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressRoutePublicationController.REPORT;
import static top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressRoutePublicationController.RESOLVE;

class DdcTenantIngressHttpTest {
    private static final String PREFIX = "egon.cola.component.tianshu.tenant-ingress.";
    private static final String ALTERNATE_OWNER = "7202";
    private static final URI ISSUER = URI.create("https://id.test.example/tenants/" + ALTERNATE_OWNER);
    private static final URI RESOURCE = URI.create("https://tianshu.test.example/api");
    private static final Set<String> SCOPES = Set.of(DdcTenantIngressProperties.SNAPSHOT_SCOPE);

    @Test
    void twoReplicasServeIdenticalPinnedBytesWithIndependentExpiryAndNoAuthorityInvocation() throws Exception {
        var now = new AtomicLong(100L);
        var authority = mock(DdcTenantIngressLeaseService.class);
        var first = new TenantIngressSnapshotLeaseStore(CODEC, now::get);
        var second = new TenantIngressSnapshotLeaseStore(CODEC, now::get);
        var firstMvc = configMvc(first, authority);
        var secondMvc = configMvc(second, authority);
        assertThat(first.apply(100L, batch(2, 1, TenantIngressSnapshotStateEnum.SERVING))).isTrue();
        assertThat(second.apply(100L, batch(1, 1, TenantIngressSnapshotStateEnum.SERVING))).isTrue();

        byte[] bytes = successfulConfig(firstMvc.perform(ingress(get(CONFIG_PATH), "2", true)), 2)
                .andReturn().getResponse().getContentAsByteArray();
        secondMvc.perform(ingress(get(CONFIG_PATH), "2", true)).andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(content().string("throw new Error(\"TENANT_INGRESS_SNAPSHOT_UNAVAILABLE\");"));
        // The next reconciliation can load the exact same immutable revision without a notification.
        now.incrementAndGet();
        assertThat(second.apply(101L, batch(1, 1, TenantIngressSnapshotStateEnum.SERVING,
                batch(2, 1, TenantIngressSnapshotStateEnum.SERVING).entries().getFirst()))).isTrue();
        assertThat(successfulConfig(secondMvc.perform(ingress(get(CONFIG_PATH), "2", true)), 2)
                .andReturn().getResponse().getContentAsByteArray()).isEqualTo(bytes);
        assertThat(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).startsWith("window.__STELLAR_CONFIG__ = Object.freeze(")
                .contains("\\u003cshown\\u003e\\u0026").doesNotContain("<shown>");
        successfulConfig(secondMvc.perform(ingress(head(CONFIG_PATH), "1", true)), 1).andExpect(content().bytes(new byte[0]));
        secondMvc.perform(ingress(get(CONFIG_PATH + "?tenant=7"), "1", true)).andExpect(status().isBadRequest());
        secondMvc.perform(ingress(get(CONFIG_PATH).content("tenant=7"), "1", true)).andExpect(status().isBadRequest());
        secondMvc.perform(ingress(get(CONFIG_PATH), "1", false)).andExpect(status().isForbidden());
        secondMvc.perform(ingress(get("/internal/public/tenant-ingress/reject"), "1", true))
                .andExpect(status().isNotFound()).andExpect(header().string("Cache-Control", "no-store"));

        now.set(101L + Duration.ofSeconds(15).toNanos());
        assertThat(second.apply(101L, batch(1, 1, TenantIngressSnapshotStateEnum.SERVING))).isFalse();
        secondMvc.perform(ingress(get(CONFIG_PATH), "1", true)).andExpect(status().isServiceUnavailable());
        verifyNoInteractions(authority);
    }

    @Test
    void feedAuthenticatesOnlyTheRegisteredServiceBeforeReadingOrResolvingTheBody() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",
                    Map.of(
                            DdcTenantIngressProperties.ON, "true",
                            PREFIX + "environment", "test",
                            PREFIX + "control-owner-identity-tenant-id", ALTERNATE_OWNER,
                            PREFIX + "callers.directory-reader.issuer", ISSUER.toString(),
                            PREFIX + "callers.directory-reader.resource-uri", RESOURCE.toString(),
                            PREFIX + "callers.directory-reader.app-id", "jianshen-app",
                            PREFIX + "callers.directory-reader.source-biz-code", "xingyuan",
                            PREFIX + "callers.directory-reader.source-app-code", "tianquan-jianshen",
                            PREFIX + "callers.directory-reader.apps[0]", "portal")));
            context.register(FeedConfiguration.class);
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var verifier = context.getBean(ServiceAccessTokenVerifier.class);
            var userVerifier = context.getBean(UserAccessTokenVerifier.class);
            var authority = context.getBean(DdcTenantIngressLeaseService.class);
            assertThat(context.getBean(DdcTenantIngressControlProperties.class).controlOwnerIdentityTenantId())
                    .isEqualTo(Long.parseLong(ALTERNATE_OWNER));
            when(verifier.verify("allowed")).thenReturn(valid("directory-reader"));
            when(verifier.verify("default-owner")).thenReturn(valid("directory-reader",
                    DdcTenantIngressProperties.CONTROL_OWNER, ISSUER, RESOURCE));
            when(verifier.verify("wrong-client")).thenReturn(valid("other-reader"));
            when(verifier.verify("user-token")).thenReturn(new AccessTokenVerification.Invalid<>("PRINCIPAL_TYPE_MISMATCH"));
            when(verifier.verify("uppercase-issuer")).thenReturn(valid("directory-reader", ALTERNATE_OWNER,
                    URI.create("https://ID.TEST.EXAMPLE/tenants/" + ALTERNATE_OWNER), RESOURCE));
            when(verifier.verify("uppercase-resource")).thenReturn(valid("directory-reader", ALTERNATE_OWNER, ISSUER,
                    URI.create("https://TIANSHU.TEST.EXAMPLE/api")));
            mvc.perform(post(PATH)).andExpect(status().isUnauthorized());
            mvc.perform(command("user-token", "{}")).andExpect(status().isUnauthorized());
            mvc.perform(command("wrong-client", "{}")).andExpect(status().isForbidden());
            mvc.perform(command("default-owner", "{}")).andExpect(status().isForbidden());
            mvc.perform(command("uppercase-issuer", "{}")).andExpect(status().isForbidden());
            mvc.perform(command("uppercase-resource", "{}")).andExpect(status().isForbidden());
            mvc.perform(command("allowed", "{}")).andExpect(status().isBadRequest());
            mvc.perform(command("allowed", "{\"instanceId\":\"ignored\",\"instanceId\":\"duplicate\"}"))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(authority, userVerifier);

            when(authority.resolve(any(), any())).thenReturn(batch(1, 1, TenantIngressSnapshotStateEnum.SERVING));
            String body = MAPPER.writeValueAsString(new TenantIngressSnapshotLeaseRequestDTO(INSTANCE, List.of()));
            mvc.perform(command("allowed", body)).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.issuedAt").value(NOW.toString()))
                    .andExpect(jsonPath("$.entries[0].material.identityTenantId").value("7"));

            var rejection = mock(DdcTenantIngressLeaseService.Rejected.class);
            when(rejection.reason()).thenReturn(DdcTenantIngressLeaseService.ReasonEnum.SCOPE_DENIED);
            when(authority.resolve(any(), any())).thenThrow(rejection);
            mvc.perform(command("allowed", body)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("TENANT_INGRESS_IDENTITY_MISMATCH"));
            var audit = context.getBean(IdpObservedVerificationComponent.class);
            when(audit.authorizationDenied(any(), any())).thenReturn(false);
            mvc.perform(command("allowed", body)).andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().doesNotExist("Retry-After"))
                    .andExpect(jsonPath("$.code").value("OAUTH_AUDIT_DELIVERY_UNAVAILABLE"));
        }
    }

    @Test
    void routeAuthorityRequiresExactPublisherAndSeparateScopesBeforeParsingTheReport() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            String publisher = "yuheng-publisher";
            String binding = PREFIX + "publisher-callers." + publisher + ".";
            Map<String, Object> settings = new HashMap<>(Map.of(
                    DdcTenantIngressProperties.ON, "true",
                    PREFIX + "environment", "test",
                    PREFIX + "control-owner-identity-tenant-id", ALTERNATE_OWNER,
                    binding + "issuer", ISSUER.toString(),
                    binding + "resource-uri", RESOURCE.toString(),
                    binding + "app-id", "yuheng-app",
                    binding + "source-biz-code", "xingyuan",
                    binding + "source-app-code", "yuheng"));
            int index = 0;
            for (String app : DdcTenantIngressProperties.LOCAL_APPS) {
                settings.put(binding + "apps[" + index++ + "]", app);
            }
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", settings));
            context.register(FeedConfiguration.class);
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var verifier = context.getBean(ServiceAccessTokenVerifier.class);
            var authority = context.getBean(DdcTenantIngressRoutePublicationService.class);
            when(verifier.verify("read")).thenReturn(publisher(publisher, ALTERNATE_OWNER, DdcTenantIngressProperties.ROUTE_READ_SCOPE));
            when(verifier.verify("report")).thenReturn(publisher(publisher, ALTERNATE_OWNER, DdcTenantIngressProperties.ROUTE_REPORT_SCOPE));
            when(verifier.verify("foreign")).thenReturn(publisher(publisher, "8102", DdcTenantIngressProperties.ROUTE_READ_SCOPE));
            when(verifier.verify("other-client")).thenReturn(publisher("other-publisher", ALTERNATE_OWNER,
                    DdcTenantIngressProperties.ROUTE_READ_SCOPE));
            mvc.perform(post(RESOLVE)).andExpect(status().isUnauthorized());
            mvc.perform(routeRequest(RESOLVE, "foreign", "{}")).andExpect(status().isForbidden());
            mvc.perform(routeRequest(RESOLVE, "other-client", "{}")).andExpect(status().isForbidden());
            mvc.perform(routeRequest(RESOLVE, "report", "{}")).andExpect(status().isForbidden());
            mvc.perform(routeRequest(REPORT, "read", "{invalid")).andExpect(status().isForbidden());
            mvc.perform(routeRequest(RESOLVE, "read", "{}").with(request -> {
                request.setLocalPort(TenantIngressProperties.PORT);
                return request;
            })).andExpect(status().isForbidden());
            mvc.perform(routeRequest(RESOLVE, "read", "{\"unknown\":true}")).andExpect(status().isBadRequest());
            mvc.perform(routeRequest(REPORT, "report", "{\"attempt\":1,\"attempt\":2}")).andExpect(status().isBadRequest());
            verifyNoInteractions(authority);

            when(authority.resolve(publisher)).thenReturn(new ResolveResult(NOW, "test", null, null, null, null, null, List.of()));
            mvc.perform(routeRequest(RESOLVE, "read", "{}")).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.targets").isEmpty());
            var reportId = "0f5fee71-789b-4a82-a8fb-113c7cf46ba2";
            var body = """
                    {"reportId":"%s","changeId":"901","revision":"2","attempt":1,"observedAt":"%s",
                     "action":"FINALIZE","targets":[{"code":"alpha","host":"%s","fence":"1","outcome":"FAILED",
                     "reasonCode":"TENANT_INGRESS_ROUTE_FAILURE","routes":[],"services":[],"probes":[]}],"history":null}
                    """.formatted(reportId, NOW, HOST);
            mvc.perform(routeRequest(REPORT, "report", body.replace("\"revision\":\"2\"", "\"revision\":2")))
                    .andExpect(status().isBadRequest());
            mvc.perform(routeRequest(REPORT, "report", body.replace("\"probes\":", "\"unexpected\":0,\"probes\":")))
                    .andExpect(status().isBadRequest());
            mvc.perform(routeRequest(REPORT, "report", body.replace("\"FINALIZE\"", "\"finalize\"")))
                    .andExpect(status().isBadRequest());
            mvc.perform(routeRequest(REPORT, "report", body.replace("\"FINALIZE\"", "0")))
                    .andExpect(status().isBadRequest());
            when(authority.report(eq(publisher), any()))
                    .thenReturn(new ReportResult(reportId, "FAILED", null));
            mvc.perform(routeRequest(REPORT, "report", body)).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.reportId").value(reportId));
        }
    }

    private static MockHttpServletRequestBuilder routeRequest(String path, String token, String body) {
        return post(path).header("Authorization", "Bearer " + token).contentType("application/json").content(body);
    }

    private static AccessTokenVerification.Valid<ServiceIdentityPrincipal> publisher(String client, String owner, String scope) {
        var scopes = Set.of(scope);
        var principal = new ServiceIdentityPrincipal(client, owner, client, "fixture-token", RESOURCE, 1L, scopes,
                "xingyuan", "yuheng", "test", "fixture-credential", NOW, NOW.plusSeconds(60), "yuheng-app", ServiceTokenContext.TENANT);
        return new AccessTokenVerification.Valid<>(principal, scopes,
                new TokenAuditProofBO(ISSUER, RESOURCE, "a".repeat(64), "b".repeat(64), "c".repeat(64)), ISSUER);
    }

    private static MockMvc configMvc(TenantIngressSnapshotLeaseStore store, DdcTenantIngressLeaseService authority) {
        var properties = new TenantIngressProperties();
        properties.setEnabled(true);
        properties.setReceiver(TenantIngressReceiverEnum.TIANSHU);
        properties.setTrustedPeerCidrs(List.of("127.0.0.1/32"));
        var errors = new TenantIngressErrorWriter(MAPPER);
        return MockMvcBuilders.standaloneSetup(new DdcTenantIngressConfigController(errors),
                        new DdcTenantIngressLeaseController(MAPPER, mock(ValidationUtils.class), authority, errors,
                                new DdcAdminAuthenticationEntryPoint(MAPPER)))
                .addFilters(new TenantIngressContextFilter(properties, store, errors)).build();
    }

    private static ResultActions successfulConfig(ResultActions result, long revision) throws Exception {
        return result.andExpect(status().isOk()).andExpect(content().contentType("application/javascript;charset=utf-8"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Vary", "Host"))
                .andExpect(header().string("X-Stellar-Entry-Revision", Long.toString(revision)))
                .andExpect(header().string("X-Stellar-Entry-Digest", CODEC.digest(material(revision))))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    private static MockHttpServletRequestBuilder ingress(MockHttpServletRequestBuilder request, String revision, boolean dedicated) {
        return request.header("X-Stellar-Tenant-Id", "7").header("X-Stellar-App-Code", "portal")
                .header("X-Stellar-Entry-Revision", revision).with(servlet -> {
                    TenantIngressTransportVO.capture(servlet, dedicated, dedicated ? 18128 : 18080,
                            "127.0.0.1", List.of(HOST));
                    return servlet;
                });
    }

    private static TenantIngressSnapshotLeaseResponseDTO batch(long revision, long fence, TenantIngressSnapshotStateEnum state,
            TenantIngressSnapshotLeaseEntryDTO... other) {
        var material = material(revision);
        var entries = new java.util.ArrayList<>(List.of(other));
        entries.addFirst(new TenantIngressSnapshotLeaseEntryDTO(HOST, Long.toString(revision), CODEC.digest(material),
                Long.toString(fence), state, material));
        return new TenantIngressSnapshotLeaseResponseDTO(NOW, NOW.plusSeconds(15), entries);
    }

    private static MockHttpServletRequestBuilder command(String bearer, String content) {
        return post(PATH).header("Authorization", "Bearer " + bearer).contentType("application/json").content(content);
    }

    private static AccessTokenVerification.Valid<ServiceIdentityPrincipal> valid(String client) {
        return valid(client, ALTERNATE_OWNER, ISSUER, RESOURCE);
    }

    private static AccessTokenVerification.Valid<ServiceIdentityPrincipal> valid(
            String client, String owner, URI issuer, URI resource) {
        var principal = new ServiceIdentityPrincipal(client, owner, client,
                "fixture-token", resource, 1L, SCOPES, "xingyuan", "tianquan-jianshen", "test", "fixture-credential",
                NOW, NOW.plusSeconds(60), "jianshen-app", ServiceTokenContext.TENANT);
        return new AccessTokenVerification.Valid<>(principal, SCOPES,
                new TokenAuditProofBO(issuer, resource, "a".repeat(64), "b".repeat(64), "c".repeat(64)), issuer);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableConfigurationProperties({DdcTenantIngressProperties.class, DdcTenantIngressControlProperties.class})
    @Import({DdcTenantIngressSecurityConfiguration.class, DdcTenantIngressLeaseController.class,
            DdcTenantIngressRoutePublicationController.class, DdcTenantIngressExceptionAdvice.class})
    static class FeedConfiguration {
        @Bean("jacksonObjectMapper") ObjectMapper mapper() { return MAPPER; }
        @Bean TenantIngressErrorWriter tenantIngressErrorWriter() { return new TenantIngressErrorWriter(MAPPER); }
        @Bean DdcAdminAuthenticationEntryPoint ddcAdminAuthenticationEntryPoint() { return new DdcAdminAuthenticationEntryPoint(MAPPER); }
        @Bean UserAccessTokenVerifier userAccessTokenVerifier() { return mock(UserAccessTokenVerifier.class); }
        @Bean ServiceAccessTokenVerifier serviceAccessTokenVerifier() { return mock(ServiceAccessTokenVerifier.class); }
        @Bean IdpObservedVerificationComponent audit() {
            var observations = mock(IdpObservedVerificationComponent.class);
            when(observations.enabled()).thenReturn(true);
            when(observations.authenticationFailure()).thenReturn(true);
            when(observations.authorizationDenied(any(), any())).thenReturn(true);
            return observations;
        }
        @Bean IdpSecurityObservationFilter idpSecurityObservationFilter(IdpObservedVerificationComponent observations) {
            return new IdpSecurityObservationFilter(observations, new IdpEndpointAuthenticationPolicy(List.of(), List.of(PATH, RESOLVE, REPORT), false));
        }
        @Bean DdcTenantIngressLeaseService ddcTenantIngressLeaseService() { return mock(DdcTenantIngressLeaseService.class); }
        @Bean DdcTenantIngressRoutePublicationService ddcTenantIngressRoutePublicationService() {
            return mock(DdcTenantIngressRoutePublicationService.class);
        }
        @Bean(destroyMethod = "close") jakarta.validation.ValidatorFactory leaseValidationFactory() {
            return Validation.buildDefaultValidatorFactory();
        }
        @Bean ValidationUtils validationUtils(jakarta.validation.ValidatorFactory leaseValidationFactory) {
            return new ValidationUtils(leaseValidationFactory.getValidator());
        }
    }
}
