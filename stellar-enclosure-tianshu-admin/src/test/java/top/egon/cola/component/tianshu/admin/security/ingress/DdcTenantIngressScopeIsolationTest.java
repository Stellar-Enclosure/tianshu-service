package top.egon.cola.component.tianshu.admin.security.ingress;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.apache.shardingsphere.sql.parser.engine.api.CacheOption;
import org.apache.shardingsphere.sql.parser.engine.api.SQLParserEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.core.pojo.PageQuery;
import top.egon.cola.component.tianshu.admin.config.DdcAdminProperties;
import top.egon.cola.component.tianshu.admin.config.DdcGlobalExceptionHandler;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressScopeExceptionAdvice;
import top.egon.cola.component.tianshu.admin.controller.config.DdcConfigController;
import top.egon.cola.component.tianshu.admin.model.bo.DdcAppBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigItemBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceEnvAppBindingBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigCreateRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigPreviewQuery;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigRollbackRequest;
import top.egon.cola.component.tianshu.admin.model.bo.DdcConfigVersionBO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigUpdateRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcNamespaceEnvAppBindingRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcPublishRequest;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcConfigItemConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcConfigVersionConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcNamespaceEnvAppBindingResultConverterImpl;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigWorkloadIdentityVO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigPreviewVO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcPublishResultVO;
import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.component.tianshu.admin.repository.DdcAppRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcBizRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigBootBindingRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigItemRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcConfigVersionRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceEnvAppBindingRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcPublishAckRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcPublishTaskRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcRedisRepository;
import top.egon.cola.component.tianshu.admin.security.config.DdcConfigDeliveryTokenService;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantAdminProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantBindingDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.component.tianshu.admin.service.cache.DdcCacheService;
import top.egon.cola.component.tianshu.admin.service.config.DdcConfigService;
import top.egon.cola.component.tianshu.admin.service.config.DdcConfigSnapshotService;
import top.egon.cola.component.tianshu.admin.service.config.DdcYamlConfigValidator;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressPublicationService;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressScopeInitializer;
import top.egon.cola.component.common.mybatis.operationlog.OperationLogRecorder;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import top.egon.cola.component.tianshu.admin.service.metadata.DdcAppService;
import top.egon.cola.component.tianshu.admin.service.metadata.DdcNamespaceEnvAppBindingService;
import top.egon.cola.component.tianshu.admin.service.metadata.DdcNamespaceService;
import top.egon.cola.component.tianshu.admin.service.management.DdcManagementFacade;
import top.egon.cola.component.tianshu.admin.service.publish.DdcPublishService;
import top.egon.cola.component.tianshu.admin.service.publish.DdcPublishTaskQueryService;
import top.egon.cola.component.tianshu.admin.service.publish.PublishFailureRecorder;
import top.egon.cola.component.tianshu.model.config.DdcConfigScopeVO;
import top.egon.cola.platform.tianquan.jianshen.contract.authorization.SystemAuthorizationSnapshot;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3AuthenticationToken;
import top.egon.cola.platform.tianquan.jianshen.starter.security.Rbac3UserDetails;
import top.egon.cola.platform.tianquan.shoubing.contract.AuthenticationContext;
import top.egon.cola.platform.tianquan.shoubing.contract.IdentityPrincipal;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpSecurityObservationFilter;

import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressScopeTestFixture.controlScopePolicy;

class DdcTenantIngressScopeIsolationTest {
    private static final String OWNER = DdcTenantIngressProperties.CONTROL_OWNER;
    private static final long DATA_TENANT = 41L;
    private static final String SUBJECT = "operator-1";
    private static final String BIZ = "xingyuan";
    private static final String APP = "tenant-ingress";
    private static final String ENV = "test";
    private static final String RESOURCE = "application.yml";
    private static final String NAMESPACE = "platform-tenant-ingress";
    private static final String ID = "10001";

    private final DdcConfigItemRepository items = mock(DdcConfigItemRepository.class);
    private final DdcConfigVersionRepository versions = mock(DdcConfigVersionRepository.class);
    private final DdcNamespaceEnvAppBindingRepository bindings = mock(DdcNamespaceEnvAppBindingRepository.class);
    private final DdcPublishTaskRepository tasks = mock(DdcPublishTaskRepository.class);
    private final DdcTenantRegistry tenants = registry();
    private final DdcTenantIngressAccessPolicy policy = controlScopePolicy(tenants);
    private final DdcTenantIngressPublicationService ingressPublication = mock(DdcTenantIngressPublicationService.class);
    private final StaticListableBeanFactory ingressBeans = new StaticListableBeanFactory(
            Map.of("ddcTenantIngressPublicationService", ingressPublication));

    @BeforeEach
    void ordinaryCredentials() {
        authenticate(OWNER, Set.of(DdcPermissionCodes.READ, DdcPermissionCodes.WRITE, DdcPermissionCodes.PUBLISH,
                DdcPermissionCodes.CACHE));
        MDC.put("tenantId", Long.toString(DATA_TENANT));
        MDC.put("userId", "user:" + SUBJECT);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void ordinaryReadCannotOpenControlDocumentWithoutNamespaceBinding() {
        when(items.findByPublicId(ID)).thenReturn(Optional.of(controlledItem()));
        assertThatThrownBy(() -> configs().get(ID)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(bindings, versions);
    }

    @Test
    void ordinaryReadCannotOpenControlHistory() {
        when(items.findByPublicId(ID)).thenReturn(Optional.of(controlledItem()));
        assertThatThrownBy(() -> configs().versions(ID)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> configs().pageVersions(ID, PageQuery.defaultPage()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(versions);
    }

    @Test
    void ordinaryPublishIsDeniedBeforeUncertainTransactionRecovery() {
        var transaction = mock(TransactionTemplate.class);
        var recovery = mock(PublishFailureRecorder.class);
        when(transaction.execute(any())).thenThrow(new IllegalStateException("transaction outcome unavailable"));
        when(recovery.findCommitted("201")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> publication(transaction, recovery).publish(publishRequest(), SUBJECT))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(transaction, recovery, items, versions, tasks);
    }

    @Test
    void ordinaryMetadataWriteCannotClaimTheControlApplication() {
        var apps = mock(DdcAppRepository.class);
        var businesses = mock(DdcBizRepository.class);
        when(businesses.existsByBizCode(BIZ)).thenReturn(true);
        var service = new DdcAppService(null, apps, businesses, bindings, null, controlScopePolicy(tenants));
        var draft = DdcAppBO.builder().bizCode(BIZ).appCode(APP).appName("Tenant ingress").build();
        assertThatThrownBy(() -> service.save(draft)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(apps, businesses, bindings);
    }

    @Test
    void genericCacheCannotReadOrStoreControlContent() {
        var redis = mock(DdcRedisRepository.class);
        var cache = new DdcCacheService(items, versions, redis);
        assertThatThrownBy(() -> cache.check(BIZ, ENV, APP)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> cache.page(BIZ, ENV, APP, PageQuery.defaultPage()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> cache.rebuild(BIZ, ENV, APP)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(items, versions, redis);
    }

    @Test
    void verifiedOwnerCanReadControlContentButCannotDeleteOrUseAnUnrelatedCapability() {
        when(items.findByPublicId(ID)).thenReturn(Optional.of(controlledItem()));
        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_READ));
        assertThat(configs().get(ID).getContent()).isEqualTo("tenants: []");
        assertThat(policy.excludedScope()).isNull();
        assertThatThrownBy(() -> configs().update(DdcConfigUpdateRequest.builder().id(ID).content("changed: true").build(), SUBJECT))
                .isInstanceOf(AccessDeniedException.class);

        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_WRITE));
        assertThatThrownBy(() -> configs().delete(ID, SUBJECT, "delete"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> configs().delete(BIZ, ENV, APP, 1L, SUBJECT, "delete"))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(versions);
    }

    @Test
    void rejectsOwnerPermissionWithWrongIdentityDataTenantActorOrPrincipalType() {
        authenticate("300", Set.of(DdcPermissionCodes.TENANT_INGRESS_READ));
        assertThat(policy.canRead()).isFalse();

        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_READ));
        MDC.put("tenantId", "42");
        assertThat(policy.canRead()).isFalse();
        MDC.put("tenantId", Long.toString(DATA_TENANT));
        MDC.put("userId", "user:another");
        assertThat(policy.canRead()).isFalse();
        MDC.put("userId", "user:" + SUBJECT);

        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                SUBJECT, "", List.of(new SimpleGrantedAuthority("CAP_" + DdcPermissionCodes.TENANT_INGRESS_READ))));
        assertThat(policy.canRead()).isFalse();
    }

    @Test
    void ownerPropertyUsesTheConfiguredIdentityAndItsMappedDataTenant() {
        new ApplicationContextRunner()
                .withUserConfiguration(DdcTenantIngressAccessPolicy.class)
                .withBean("ddcTenantRegistry", DdcTenantRegistry.class,
                        () -> new DdcTenantRegistry(new DdcTenantAdminProperties().setBindings(
                                List.of(new DdcTenantBindingDTO(DATA_TENANT, "300", true)))))
                .withPropertyValues("egon.cola.component.tianshu.tenant-ingress.control-owner-identity-tenant-id=300")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var configured = context.getBean(DdcTenantIngressAccessPolicy.class);
                    assertThat(configured.canRead()).isFalse();
                    authenticate("300", Set.of(DdcPermissionCodes.TENANT_INGRESS_READ));
                    assertThat(configured.controlOwnerIdentityTenantId()).isEqualTo("300");
                    assertThat(configured.requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_READ).tenantId())
                            .isEqualTo(DATA_TENANT);
                });
    }

    @Test
    void ordinaryPreviewFindAndSaveAreDeniedBeforeProjectionOrMutation() {
        var draft = DdcConfigCreateRequest.builder().bizCode(BIZ).appCode(APP).env(ENV).resourceName(RESOURCE)
                .format("YAML").content("tenants: []").build();
        var preview = DdcConfigPreviewQuery.builder().bizCode(BIZ).appCode(APP).env(ENV)
                .content("tenants: []").build();
        assertThatThrownBy(() -> configs().find(BIZ, ENV, APP)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> configs().preview(preview)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> configs().create(draft, SUBJECT)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> configs().upsert(draft, 0L, SUBJECT)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(items, versions, bindings, tasks);

        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_WRITE));
        assertThatThrownBy(() -> configs().create(draft.setNamespaceCode("other"), SUBJECT))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> configs().create(draft.setNamespaceCode(NAMESPACE).setEnv("prod"), SUBJECT))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> configs().create(draft.setEnv(ENV).setFormat("yaml"), SUBJECT))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(items, versions, bindings, tasks);
    }

    @Test
    void replayAndRetryCheckPersistedTaskBeforeRecoveryOrVersionRead() {
        var transaction = mock(TransactionTemplate.class);
        var recovery = mock(PublishFailureRecorder.class);
        when(transaction.execute(any())).thenAnswer(invocation -> invocation.<TransactionCallback<?>>getArgument(0)
                .doInTransaction(new SimpleTransactionStatus()));
        when(tasks.findByChangeId("201")).thenReturn(Optional.of(controlledTask()));
        var regular = controlledItem().setBizCode("regular");
        when(items.findForPublishByBizCodeAndEnvAndAppCodeAndResourceName("regular", ENV, APP, RESOURCE))
                .thenReturn(Optional.of(regular));
        var request = publishRequest();
        request.setBizCode("regular");
        assertThatThrownBy(() -> publication(transaction, recovery).publish(request, SUBJECT))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> publication(transaction, recovery).retry("201", SUBJECT))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(recovery, versions);
    }

    @Test
    void publishByIdUsesPersistedScopeAndRequiresOnlyTheDedicatedPublishCapability() {
        var transaction = mock(TransactionTemplate.class);
        var recovery = mock(PublishFailureRecorder.class);
        when(items.findByPublicId(ID)).thenReturn(Optional.of(controlledItem()));
        var request = publishRequest();
        request.setBizCode("forged");
        request.setResourceName("forged.yml");
        var publication = publication(transaction, recovery);
        assertThatThrownBy(() -> publication.publishById(ID, request, SUBJECT))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(transaction, recovery, versions);

        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_PUBLISH));
        when(ingressPublication.publish(request, SUBJECT)).thenReturn(DdcPublishResultVO.from(controlledTask()));
        assertThat(publication.publishById(ID, request, SUBJECT).getChangeId()).isEqualTo("201");
        assertThat(request.getBizCode()).isEqualTo(BIZ);
        assertThat(request.getResourceName()).isEqualTo(RESOURCE);
        assertThat(policy.canRead()).isFalse();
        verifyNoInteractions(transaction, recovery, versions);
    }

    @Test
    void controlledPreviewUsesTheExistingDtoWithoutNativeTargets() {
        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_READ, DdcPermissionCodes.TENANT_INGRESS_WRITE));
        var request = DdcConfigPreviewQuery.builder().bizCode(BIZ).env(ENV).appCode(APP).content("draft").build();
        var expected = new DdcConfigPreviewVO(null, true, List.of(), List.of(), List.of());
        when(ingressPublication.preview(request)).thenReturn(expected);

        assertThat(configs().preview(request)).isSameAs(expected);
        verifyNoInteractions(items, versions);
    }

    @Test
    void controlledRollbackValidatesHistoricalInputBeforeAnyDraftWriteAndKeepsAcceptedPointer() {
        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_WRITE));
        var item = controlledItem().setPublishedVersion(3L).setCurrentVersion(5L);
        var history = DdcConfigVersionBO.builder().tenantId(DATA_TENANT).configItemId(item.getId()).configId(ID)
                .bizCode(BIZ).appCode(APP).env(ENV).namespace(NAMESPACE).resourceName(RESOURCE).format("YAML")
                .configRevision(2L).newContent("historic").build();
        var request = new DdcConfigRollbackRequest();
        request.setConfigId(ID);
        request.setVersion(2L);
        when(items.findByPublicId(ID)).thenReturn(Optional.of(item));
        when(versions.findByConfigIdAndVersion(ID, 2L)).thenReturn(Optional.of(history));
        when(ingressPublication.freezeDraft(item, "historic"))
                .thenThrow(new DdcTenantIngressException(409, "TENANT_INGRESS_EXPLICIT_DISABLE_REQUIRED"));

        assertThatThrownBy(() -> configs().rollback(request, SUBJECT))
                .hasMessage("TENANT_INGRESS_EXPLICIT_DISABLE_REQUIRED");
        verify(items, never()).update(any());
        verify(versions, never()).insert(any());

        var draft = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode().put("kind", "TENANT_INGRESS_DRAFT");
        doReturn(draft).when(ingressPublication).freezeDraft(item, "historic");
        when(items.update(item)).thenReturn(item);
        assertThat(configs().rollback(request, SUBJECT).getCurrentVersion()).isEqualTo(6L);
        assertThat(item.getPublishedVersion()).isEqualTo(3L);
        verify(items, never()).advancePublishedVersion(any(), any(), any(), any());
        verify(versions).insert(argThat(version ->
                "ROLLBACK".equals(version.getChangeType()) && NAMESPACE.equals(version.getNamespace())
                        && draft.equals(version.getManifestJson()) && version.getConfigRevision() == 6L));
    }

    @Test
    void reservedTaskDetailIsGuardedInTheQueryServiceAndJavaFacade() {
        var ack = mock(DdcPublishAckRepository.class);
        when(tasks.findByChangeId("201")).thenReturn(Optional.of(controlledTask()));
        var query = new DdcPublishTaskQueryService(tasks, policy);
        var facade = new DdcManagementFacade(configs(), null, tasks, ack, null, null, null, null, null, null,
                tenants, Clock.systemUTC(), policy);
        assertThatThrownBy(() -> query.detailResult("201")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> facade.getPublishTask("201")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(ack, items, versions);

        authenticate(OWNER, Set.of(DdcPermissionCodes.TENANT_INGRESS_READ));
        assertThat(query.detailResult("201")).isPresent();
        assertThat(facade.getPublishTask("201").changeId()).isEqualTo("201");
    }

    @Test
    void genericMetadataCannotDisableOrRetargetTheReservedBindings() {
        var apps = mock(DdcAppRepository.class);
        var namespaces = mock(DdcNamespaceRepository.class);
        var businesses = mock(DdcBizRepository.class);
        when(apps.findByPublicId("app")).thenReturn(Optional.of(DdcAppBO.builder().bizCode(BIZ).appCode(APP).build()));
        when(namespaces.findByPublicId("namespace")).thenReturn(Optional.of(
                DdcNamespaceBO.builder().bizCode(BIZ).namespaceCode(NAMESPACE).build()));
        when(bindings.findByPublicId("binding")).thenReturn(Optional.of(
                DdcNamespaceEnvAppBindingBO.builder().bizCode(BIZ).namespaceCode(NAMESPACE).appCode(APP).build()));
        var app = new DdcAppService(null, apps, businesses, bindings, null, policy);
        var namespace = new DdcNamespaceService(namespaces, businesses, bindings, policy);
        var binding = new DdcNamespaceEnvAppBindingService(bindings, namespaces, apps, null,
                new DdcNamespaceEnvAppBindingResultConverterImpl(), policy);
        assertThatThrownBy(() -> app.setEnabled("app", false)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> namespace.delete("namespace")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> binding.update("binding",
                new DdcNamespaceEnvAppBindingRequest(BIZ, "other", ENV, "ordinary", false)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> binding.create(new DdcNamespaceEnvAppBindingRequest(BIZ, "other", ENV, APP, false)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> binding.delete("binding")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(businesses);
    }

    @Test
    void genericPullAndWorkloadSnapshotRejectBeforeReadingTheControlDocument() {
        var tenant = new DdcTenantContextDTO(DATA_TENANT, OWNER, "service:workload");
        var workload = new DdcConfigWorkloadIdentityVO(tenant,
                new DdcConfigScopeVO(Long.toString(DATA_TENANT), BIZ, ENV, APP, RESOURCE),
                "target", 1L, "cluster", "apps", "workload", "pod", "container", "container-id", "boot");
        var boots = mock(DdcConfigBootBindingRepository.class);
        var tokens = mock(DdcConfigDeliveryTokenService.class);
        var service = new DdcConfigSnapshotService(items, versions, boots, new DdcTenantContextExecutor(), tokens,
                Clock.systemUTC(), Duration.ofSeconds(30));
        assertThat(configs().pull(BIZ, ENV, APP, RESOURCE, 1L)).isEmpty();
        assertThatThrownBy(() -> service.snapshot(workload, null)).isInstanceOfSatisfying(
                DdcConfigSnapshotService.Rejected.class, failure -> assertThat(failure.status()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(items, versions, boots, tokens);
    }

    @Test
    void scopeExceptionUsesForbiddenOnlyAfterConfirmedAudit() {
        var advice = new DdcTenantIngressScopeExceptionAdvice();
        var request = new MockHttpServletRequest();
        var failure = new DdcTenantIngressAccessPolicy.Forbidden();
        String callback = IdpSecurityObservationFilter.class.getName() + ".deniedCallback";
        request.setAttribute(callback, (BooleanSupplier) () -> true);
        var denied = advice.forbidden(failure, request);
        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(denied.getHeaders().getCacheControl()).isEqualTo("no-store");

        var unconfirmed = new MockHttpServletRequest();
        unconfirmed.setAttribute(callback, (BooleanSupplier) () -> false);
        var unavailable = advice.forbidden(failure, unconfirmed);
        assertThat(unavailable.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(unavailable.getBody().status()).isEqualTo("OAUTH_AUDIT_DELIVERY_UNAVAILABLE");
        assertThat(unavailable.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    void protectedHistoryMapsThroughMvcWithoutExposingItsContent() throws Exception {
        when(items.findByPublicId(ID)).thenReturn(Optional.of(controlledItem()));
        var mvc = MockMvcBuilders.standaloneSetup(new DdcConfigController(configs(), mock(DdcPublishService.class)))
                .setControllerAdvice(new DdcTenantIngressScopeExceptionAdvice(), new DdcGlobalExceptionHandler()).build();
        mvc.perform(get("/api/v1/tianshu/configs/{id}/versions", ID))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value(DdcTenantIngressAccessPolicy.FORBIDDEN_CODE));
        verifyNoInteractions(versions);
    }

    @Test
    void pageCountAndListBindTheSameExclusionAndParseAsPostgres() throws Exception {
        assertStatementExclusion("DdcConfigItemMapper", "selectSearch", "selectPage", "countPage");
        assertStatementExclusion("DdcPublishTaskMapper", "selectAll", "selectSearch", "countSearch");
        assertStatementExclusion("DdcAppMapper", "selectPage", "countPage");
        assertStatementExclusion("DdcNamespaceMapper", "selectPage", "countPage");
        assertStatementExclusion("DdcNamespaceEnvAppBindingMapper", "selectJoinedList", "selectJoinedPage", "countJoinedPage");
    }

    private void assertStatementExclusion(String mapper, String... statements) throws Exception {
        var configuration = new Configuration();
        String resource = "mybatis/mapper/tianshu/" + mapper + ".xml";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertThat(input).isNotNull();
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        var parser = new SQLParserEngine("PostgreSQL", new CacheOption(16, 32));
        List<String> exclusionPaths = null;
        for (String name : statements) {
            var statement = configuration.getMappedStatement("top.egon.cola.component.tianshu.admin.dao." + mapper + "." + name);
            var parameters = Map.of("tenantId", DATA_TENANT, "excludedScope", policy.excludedScope(),
                    "limit", 1, "offset", 0, "includeDeleted", true);
            var restricted = statement.getBoundSql(parameters);
            String sql = restricted.getSql().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            assertThat(sql).contains("tenant_id = ?", "deleted_at is null", "and not (");
            if (sql.contains("limit ?")) {
                assertThat(sql.indexOf("and not (")).isLessThan(sql.indexOf("limit ?"));
            }
            assertThat(parser.parse(restricted.getSql(), false)).isNotNull();
            var paths = restricted.getParameterMappings().stream().map(ParameterMapping::getProperty)
                    .filter(path -> path.startsWith("excludedScope.")).toList();
            assertThat(paths).isNotEmpty();
            if (exclusionPaths != null) assertThat(paths).isEqualTo(exclusionPaths);
            exclusionPaths = paths;
            assertThat(statement.getBoundSql(Map.of("tenantId", DATA_TENANT, "limit", 1, "offset", 0, "includeDeleted", true))
                    .getParameterMappings()).noneMatch(mapping -> mapping.getProperty().startsWith("excludedScope."));
        }
    }

    private DdcConfigService configs() {
        return new DdcConfigService(items, versions, new DdcConfigItemConverterImpl(),
                new DdcConfigVersionConverterImpl(), mock(OperationLogRecorder.class), bindings, tasks,
                new DdcYamlConfigValidator(1_048_576), null, null, tenants, policy,
                ingressBeans.getBeanProvider(DdcTenantIngressPublicationService.class),
                ingressBeans.getBeanProvider(DdcTenantIngressScopeInitializer.class));
    }

    private DdcPublishService publication(TransactionTemplate transaction, PublishFailureRecorder recovery) {
        return new DdcPublishService(items, versions, tasks, null, null, recovery, new DdcAdminProperties(),
                new DdcYamlConfigValidator(1_048_576), transaction, Clock.systemUTC(), null, null, tenants, policy,
                ingressBeans.getBeanProvider(DdcTenantIngressPublicationService.class));
    }

    private static DdcPublishRequest publishRequest() {
        var request = new DdcPublishRequest();
        request.setBizCode(BIZ);
        request.setAppCode(APP);
        request.setEnv(ENV);
        request.setResourceName(RESOURCE);
        request.setFormat("YAML");
        request.setContent("tenants: []");
        request.setChangeId("201");
        request.setExpectedVersion(1L);
        return request;
    }

    private static DdcPublishTaskBO controlledTask() {
        return DdcPublishTaskBO.builder().changeId("201").tenantId(DATA_TENANT).bizCode(BIZ).env(ENV)
                .appCode(APP).resourceName(RESOURCE).status("PENDING").build();
    }

    private static DdcConfigItemBO controlledItem() {
        return DdcConfigItemBO.builder().id(1L).publicId(ID).tenantId(DATA_TENANT).bizCode(BIZ).env(ENV)
                .appCode(APP).namespace(NAMESPACE).resourceName(RESOURCE).format("YAML").content("tenants: []")
                .currentVersion(1L).enabled(true).deleted(false).build();
    }

    private static void authenticate(String tenant, Set<String> permissions) {
        Instant issued = Instant.parse("2026-12-02T00:00:00Z");
        var identity = new IdentityPrincipal(SUBJECT, tenant, "token-1", Set.of("tianshu-admin-web"), issued,
                issued.plusSeconds(900), AuthenticationContext.password());
        var snapshot = new SystemAuthorizationSnapshot(tenant, SUBJECT, "41", "tianshu-admin", 1L, 1L,
                List.of("test-role"), permissions, Map.of(), Map.of(), "test-snapshot", issued, issued.plusSeconds(900));
        SecurityContextHolder.getContext().setAuthentication(new Rbac3AuthenticationToken(new Rbac3UserDetails(identity, snapshot)));
    }

    private static DdcTenantRegistry registry() {
        var properties = new DdcTenantAdminProperties();
        properties.setBindings(List.of(new DdcTenantBindingDTO(DATA_TENANT, OWNER, true)));
        var registry = new DdcTenantRegistry(properties);
        registry.initialize();
        return registry;
    }
}
