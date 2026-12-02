package top.egon.cola.component.tianshu.admin.service.config;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.KnownRevisionBO;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressSnapshotRepository;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantBindingDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotStateEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotKnownDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseRequestDTO;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.*;

class DdcTenantIngressLeaseServiceTest {
    private static final Set<String> PORTAL = Set.of("portal");
    private final DdcTenantIngressSnapshotRepository repository = mock(DdcTenantIngressSnapshotRepository.class);
    private final DdcTenantRegistry tenants = mock(DdcTenantRegistry.class);
    private final TransactionTemplate transaction = mock(TransactionTemplate.class);
    private final DdcTenantIngressLeaseService service = new DdcTenantIngressLeaseService(repository, tenants,
            new DdcTenantContextExecutor(), transaction, Clock.fixed(NOW, ZoneOffset.UTC), MAPPER, CODEC,
            new DdcTenantIngressProperties("test", Map.of()));

    DdcTenantIngressLeaseServiceTest() {
        String owner = DdcTenantIngressProperties.CONTROL_OWNER;
        when(tenants.requireByIdentityTenantId(owner)).thenReturn(new DdcTenantBindingDTO(101L, owner, true));
        when(transaction.execute(any())).thenAnswer(call ->
                ((TransactionCallback<?>) call.getArgument(0)).doInTransaction(mock(TransactionStatus.class)));
    }

    @Test
    void sendsFullMaterialOnceAndUsesMappedControlOwnerBeforeStartingTheBatch() {
        var snapshot = row(1L, 1L, 1L, false);
        when(repository.readPrimaryBatch("test", PORTAL, List.of(), 1001)).thenAnswer(call -> {
            assertThat(MDC.get("tenantId")).isEqualTo("101");
            assertThat(MDC.get("userId")).isEqualTo("service:tenant-ingress");
            return List.of(snapshot);
        });
        when(repository.readPrimaryBatch("test", PORTAL, List.of(new KnownRevisionBO(HOST, 1)), 1002))
                .thenReturn(List.of(snapshot));
        var first = service.resolve(request(), PORTAL);
        assertThat(first.issuedAt()).isEqualTo(NOW);
        assertThat(first.expiresAt()).isEqualTo(NOW.plusSeconds(15));
        assertThat(first.entries()).singleElement().satisfies(entry -> {
            assertThat(entry.material()).isEqualTo(material(1));
            assertThat(entry.state()).isEqualTo(TenantIngressSnapshotStateEnum.SERVING);
        });
        var resumed = service.resolve(request(new TenantIngressSnapshotKnownDTO(HOST, "1", snapshot.digest(), "1")), PORTAL);
        assertThat(resumed.entries()).singleElement().satisfies(entry -> assertThat(entry.material()).isNull());
        assertThat(MDC.get("tenantId")).isNull();
    }

    @Test
    void grantsNoLeaseOnPrimaryFailureOrOverflowAndKeepsHigherFenceRevocation() {
        when(repository.readPrimaryBatch("test", PORTAL, List.of(), 1001))
                .thenThrow(new IllegalStateException("private driver failure"))
                .thenReturn(Collections.nCopies(1001, row(1, 1, 1, false)));
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatExceptionOfType(DdcTenantIngressLeaseService.Rejected.class)
                    .isThrownBy(() -> service.resolve(request(), PORTAL))
                    .matches(failure -> failure.reason() == DdcTenantIngressLeaseService.ReasonEnum.UNAVAILABLE);
        }
        var old = row(1, 2, 1, true);
        when(repository.readPrimaryBatch("test", PORTAL, List.of(new KnownRevisionBO(HOST, 1)), 1002))
                .thenReturn(List.of(old));
        assertThat(service.resolve(request(new TenantIngressSnapshotKnownDTO(HOST, "1", old.digest(), "1")), PORTAL).entries())
                .singleElement().satisfies(entry -> {
                    assertThat(entry.fence()).isEqualTo("2");
                    assertThat(entry.state()).isEqualTo(TenantIngressSnapshotStateEnum.REVOKED);
                    assertThat(entry.material()).isNull();
                });
        assertThatExceptionOfType(DdcTenantIngressLeaseService.Rejected.class)
                .isThrownBy(() -> service.resolve(request(new TenantIngressSnapshotKnownDTO(HOST, "1", old.digest(), "3")), PORTAL))
                .matches(failure -> failure.reason() == DdcTenantIngressLeaseService.ReasonEnum.UNAVAILABLE);
    }

    @Test
    void rejectsMalformedKnownAndCannotListAManifestOutsideTheCallerAppScope() {
        var snapshot = row(1, 1, 1, false);
        var known = new TenantIngressSnapshotKnownDTO(HOST, "1", snapshot.digest(), "1");
        assertThatExceptionOfType(DdcTenantIngressLeaseService.Rejected.class)
                .isThrownBy(() -> service.resolve(request(known, known), PORTAL))
                .matches(failure -> failure.reason() == DdcTenantIngressLeaseService.ReasonEnum.INVALID_REQUEST);
        verifyNoInteractions(repository);
        when(repository.readPrimaryBatch("test", Set.of("yuheng"), List.of(new KnownRevisionBO(HOST, 1)), 1002))
                .thenReturn(List.of());
        assertThatExceptionOfType(DdcTenantIngressLeaseService.Rejected.class)
                .isThrownBy(() -> service.resolve(request(known), Set.of("yuheng")))
                .matches(failure -> failure.reason() == DdcTenantIngressLeaseService.ReasonEnum.SCOPE_DENIED);
    }

    @Test
    void returnsScopedRetiredKnownWithoutServingOrResendingMaterial() {
        var old = row(1, 2, 1, true);
        var retired = new DdcTenantIngressLeaseRowBO(
                old.host(), old.identityTenantId(), old.revision(), old.fence(), old.revisionFence(), old.revoked(),
                "REVOKED", old.digest(), old.material(), true);
        when(repository.readPrimaryBatch("test", PORTAL, List.of(new KnownRevisionBO(HOST, 1)), 1002))
                .thenReturn(List.of(retired));
        var known = new TenantIngressSnapshotKnownDTO(HOST, "1", old.digest(), "1");
        assertThat(service.resolve(request(known), PORTAL).entries()).singleElement().satisfies(entry -> {
            assertThat(entry.state()).isEqualTo(TenantIngressSnapshotStateEnum.REVOKED);
            assertThat(entry.fence()).isEqualTo("2");
            assertThat(entry.material()).isNull();
        });
        assertThatExceptionOfType(DdcTenantIngressLeaseService.Rejected.class)
                .isThrownBy(() -> service.resolve(request(new TenantIngressSnapshotKnownDTO(HOST, "1", "b".repeat(64), "1")), PORTAL))
                .matches(failure -> failure.reason() == DdcTenantIngressLeaseService.ReasonEnum.SCOPE_DENIED);
    }

    private static TenantIngressSnapshotLeaseRequestDTO request(TenantIngressSnapshotKnownDTO... known) {
        return new TenantIngressSnapshotLeaseRequestDTO(INSTANCE, List.of(known));
    }
}
