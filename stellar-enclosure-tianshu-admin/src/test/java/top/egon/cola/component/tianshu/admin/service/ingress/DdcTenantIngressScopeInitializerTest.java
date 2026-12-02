package top.egon.cola.component.tianshu.admin.service.ingress;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import top.egon.cola.component.tianshu.admin.model.bo.DdcAppBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcBizBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcEnvBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceEnvAppBindingBO;
import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.component.tianshu.admin.repository.DdcAppRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcBizRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcEnvRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceEnvAppBindingRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceRepository;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.APP_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.BIZ_CODE;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.ENV;
import static top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy.NAMESPACE_CODE;

class DdcTenantIngressScopeInitializerTest {
    private static final long OWNER = 41L;
    private static final Instant NOW = Instant.parse("2026-12-02T06:17:30Z");
    private final DdcTenantIngressAccessPolicy access = mock(DdcTenantIngressAccessPolicy.class);
    private final DdcBizRepository businesses = mock(DdcBizRepository.class);
    private final DdcEnvRepository environments = mock(DdcEnvRepository.class);
    private final DdcAppRepository apps = mock(DdcAppRepository.class);
    private final DdcNamespaceRepository namespaces = mock(DdcNamespaceRepository.class);
    private final DdcNamespaceEnvAppBindingRepository bindings = mock(DdcNamespaceEnvAppBindingRepository.class);
    private final DdcTenantIngressScopeInitializer initializer = new DdcTenantIngressScopeInitializer(
            access, businesses, environments, apps, namespaces, bindings, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void writableTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        when(access.requireControlOwner(DdcPermissionCodes.TENANT_INGRESS_WRITE))
                .thenReturn(new DdcTenantContextDTO(OWNER, "identity-owner", "actor"));
        when(businesses.findByBizCode(BIZ_CODE)).thenReturn(Optional.of(DdcBizBO.builder()
                .id(1L).tenantId(OWNER).bizCode(BIZ_CODE).enabled(true).build()));
        when(environments.findByEnvCode(ENV)).thenReturn(Optional.of(DdcEnvBO.builder()
                .id(2L).tenantId(OWNER).envCode(ENV).enabled(true).build()));
    }

    @AfterEach
    void clearTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    @Test
    void createsOnlyTheFixedMetadataInTheMappedOwnerScope() {
        when(apps.insert(any())).thenAnswer(call -> call.<DdcAppBO>getArgument(0).setId(3L));
        when(namespaces.insert(any())).thenAnswer(call -> call.<DdcNamespaceBO>getArgument(0).setId(4L));

        initializer.initialize();

        verify(apps).insert(argThat(app -> OWNER == app.getTenantId() && BIZ_CODE.equals(app.getBizCode())
                && APP_CODE.equals(app.getAppCode()) && Boolean.TRUE.equals(app.getEnabled())));
        verify(namespaces).insert(argThat(namespace -> OWNER == namespace.getTenantId() && BIZ_CODE.equals(namespace.getBizCode())
                && NAMESPACE_CODE.equals(namespace.getNamespaceCode()) && Boolean.TRUE.equals(namespace.getEnabled())));
        verify(bindings).insert(argThat(binding -> OWNER == binding.getTenantId() && 3L == binding.getAppId()
                && 4L == binding.getNamespaceId() && ENV.equals(binding.getEnvCode()) && Boolean.TRUE.equals(binding.getEnabled())
                && LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).equals(binding.getCreatedAt())));
    }

    @Test
    void validatesExistingMetadataWithoutRewritingAnyRow() {
        var app = DdcAppBO.builder().id(3L).tenantId(OWNER).bizCode(BIZ_CODE).appCode(APP_CODE).enabled(true).build();
        var namespace = DdcNamespaceBO.builder().id(4L).tenantId(OWNER).bizCode(BIZ_CODE).namespaceCode(NAMESPACE_CODE)
                .enabled(true).build();
        var binding = DdcNamespaceEnvAppBindingBO.builder().id(5L).tenantId(OWNER).namespaceId(4L).appId(3L)
                .bizCode(BIZ_CODE).appCode(APP_CODE).namespaceCode(NAMESPACE_CODE).envCode(ENV).enabled(true).build();
        when(apps.findByBizCodeAndAppCode(BIZ_CODE, APP_CODE)).thenReturn(Optional.of(app));
        when(namespaces.findByBizCodeAndNamespaceCode(BIZ_CODE, NAMESPACE_CODE)).thenReturn(Optional.of(namespace));
        when(bindings.findAll(BIZ_CODE, NAMESPACE_CODE, null, null)).thenReturn(List.of(binding));
        when(bindings.findAll(BIZ_CODE, null, null, APP_CODE)).thenReturn(List.of(binding));

        initializer.initialize();

        verify(apps, never()).insert(any());
        verify(namespaces, never()).insert(any());
        verify(bindings, never()).insert(any());
        binding.setEnabled(false);
        assertThatThrownBy(initializer::initialize).hasMessage("TENANT_INGRESS_METADATA_CONFLICT");
        verify(bindings, never()).update(any());
    }

    @Test
    void rejectsWrongOwnerMetadataAndReadOnlyTransactions() {
        when(environments.findByEnvCode(ENV)).thenReturn(Optional.of(DdcEnvBO.builder()
                .id(2L).tenantId(7L).envCode(ENV).enabled(true).build()));
        assertThatThrownBy(initializer::initialize).hasMessage("TENANT_INGRESS_METADATA_CONFLICT");
        verifyNoInteractions(apps, namespaces, bindings);

        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
        assertThatThrownBy(initializer::initialize).hasMessage("TENANT_INGRESS_WRITE_TRANSACTION_REQUIRED");
    }
}
