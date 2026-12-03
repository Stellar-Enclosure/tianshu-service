package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.outbox.api.TransactionalOutbox;
import top.egon.cola.component.outbox.api.OutboxMessage;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.model.bo.*;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.repository.*;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressControlProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.*;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DdcTenantIngressProvisioningServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final String PROFILE = "b7a9fb1978b0e44ff424a879c69cfb596dc726b41b54259532bcb0d0f800eadd";

    @AfterEach void clean() { MDC.clear(); }

    @Test void preparesOnceAndRetainsPublishingWithSameTransactionHint() {
        var f = new Fixture();
        assertThat(f.deliver()).isTrue();
        assertThat(f.task.getStatus()).isEqualTo("PUBLISHING");
        assertThat(f.task.getPlatformEvidence().path("phase").asText()).isEqualTo("PREPARED");
        assertThat(f.task.getPlatformEvidence().path("targets")).isEmpty();
        assertThat(f.rows.get("READY").state()).isEqualTo("SUCCEEDED");
        verify(f.management).sealSnapshot(any(), any(), anyString(), anyString());
        verify(f.outbox).enqueue(any());
        assertThat(f.deliver()).isTrue();
        verify(f.client, times(1)).executeIdentity(any(), eq("IDENTITY"));
        verify(f.client, times(1)).executeIdentity(any(), eq("CLIENTS"));
        verify(f.client, times(1)).executeAuthorization(any(), eq("42"), eq("admin-subject"));
        verify(f.outbox, times(1)).enqueue(any());
    }

    @Test void durableFailureRequiresExplicitRetryAndRetainsSuccessfulSteps() {
        var f = new Fixture();
        when(f.client.executeIdentity(any(), eq("CLIENTS"))).thenThrow(new DdcTenantIngressException(503, "OWNER_TEMPORARY"))
                .thenAnswer(call -> { assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse(); return "client-receipt"; });
        assertThat(f.deliver()).isTrue();
        assertThat(f.task.getStatus()).isEqualTo("FAILED");
        assertThat(f.rows.get("IDENTITY").state()).isEqualTo("SUCCEEDED");
        assertThat(f.rows.get("CLIENTS").state()).isEqualTo("FAILED");
        assertThat(f.deliver()).isTrue();
        verify(f.client, times(1)).executeIdentity(any(), eq("CLIENTS"));
        f.retry();
        assertThat(f.deliver()).isTrue();
        assertThat(f.task.getStatus()).isEqualTo("PUBLISHING");
        verify(f.client, times(1)).executeIdentity(any(), eq("IDENTITY"));
        verify(f.client, times(2)).executeIdentity(any(), eq("CLIENTS"));
        assertThat(f.rows.get("READY").state()).isEqualTo("SUCCEEDED");
    }

    @Test void staleInFlightHeadAndOldAttemptCannotAttachOrSeal() {
        var f = new Fixture();
        when(f.client.executeIdentity(any(), eq("IDENTITY"))).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            f.item.setPublishedVersion(2L);
            return "id-receipt";
        });
        assertThat(f.deliver()).isFalse();
        verify(f.management, never()).attachIdentity(any(), anyLong());
        verify(f.management, never()).sealSnapshot(any(), any(), anyString(), anyString());
        verify(f.client, never()).executeIdentity(any(), eq("CLIENTS"));
        f.item.setPublishedVersion(1L); f.retry();
        MDC.put("tenantId", "101"); MDC.put("userId", "system:outbox:" + f.original.eventId());
        assertThat(f.service.reconcile(f.original)).isFalse();
        verify(f.client, times(1)).executeIdentity(any(), anyString());
    }

    @Test void disabledIntentNeverCreatesIdentityOrClaimsRuntimePreparation() {
        var f = new Fixture();
        f.document.set(new DdcTenantIngressDocumentBO("test", "stellar.k8s.internal.egon.top", List.of(
                new DdcTenantIngressDocumentBO.TenantBO("test1", "Test", "test1.stellar.k8s.internal.egon.top", false,
                        new DdcTenantIngressDocumentBO.ProvisioningBO("create", "admin-subject", null), List.of("portal", "tianshu"))), "{}", "a".repeat(64)));
        assertThat(f.deliver()).isTrue();
        assertThat(f.rows.get("DISABLED_LOCAL").state()).isEqualTo("SUCCEEDED");
        verifyNoInteractions(f.client, f.materials, f.outbox);
        verify(f.management, never()).sealSnapshot(any(), any(), anyString(), anyString());
        assertThat(f.task.getStatus()).isEqualTo("PUBLISHING");
    }

    @Test void onlyReleasedContinuationCanAuthorizeAndReuseIdentityAndClients() {
        var f = new Fixture(newCatalogSettings());
        var continuation = f.continuation();
        assertThat(f.deliver(continuation)).isFalse();
        assertThat(f.deliver()).isTrue();
        assertThat(f.rows.get("CATALOG_GATE").state()).isEqualTo("PENDING");
        assertThat(f.task.getStatus()).isEqualTo("PUBLISHING");
        assertThat(f.task.getPlatformEvidence().path("phase").asText()).isEqualTo("WAITING_CATALOG");
        assertThat(f.deliver()).isTrue();
        verifyNoInteractions(f.materials, f.outbox);
        verify(f.client, never()).executeAuthorization(any(), anyString(), anyString(), anyString());

        f.release();
        assertThat(f.deliver()).isTrue();
        verify(f.client, never()).executeAuthorization(any(), anyString(), anyString(), anyString());
        assertThat(f.deliver(continuation)).isTrue();
        assertThat(f.rows.get("AUTHORIZATION").state()).isEqualTo("SUCCEEDED");
        assertThat(f.rows.get("READY").state()).isEqualTo("SUCCEEDED");
        assertThat(f.deliver(continuation)).isTrue();
        verify(f.client, times(1)).executeIdentity(any(), eq("IDENTITY"));
        verify(f.client, times(1)).executeIdentity(any(), eq("CLIENTS"));
        verify(f.client, times(1)).executeAuthorization(any(), eq("42"), eq("admin-subject"), eq(PROFILE));
        verify(f.outbox, times(1)).enqueue(any());
    }

    @Test void trueAuthorizationFailureAfterReleaseUsesOnlyTheNewExplicitAttempt() {
        var f = new Fixture(newCatalogSettings());
        assertThat(f.deliver()).isTrue();
        f.release();
        when(f.client.executeAuthorization(any(), anyString(), anyString(), eq(PROFILE)))
                .thenThrow(new DdcTenantIngressException(503, "OWNER_TEMPORARY"))
                .thenReturn("auth-v2-receipt");
        assertThat(f.deliver(f.continuation())).isTrue();
        assertThat(f.rows.get("AUTHORIZATION").state()).isEqualTo("FAILED");
        assertThat(f.task.getStatus()).isEqualTo("FAILED");
        f.retry();
        assertThat(f.deliver(f.continuation())).isFalse();
        assertThat(f.deliver()).isTrue();
        assertThat(f.rows.get("READY").state()).isEqualTo("SUCCEEDED");
        assertThat(f.rows.get("CATALOG_GATE").state()).isEqualTo("SUCCEEDED");
        verify(f.client, times(1)).executeIdentity(any(), eq("CLIENTS"));
        verify(f.client, times(2)).executeAuthorization(any(), eq("42"), eq("admin-subject"), eq(PROFILE));
    }

    private static DdcTenantIngressProvisioningProperties newCatalogSettings() {
        return DdcTenantIngressPublicationServiceTest.gateProperties(Set.of("test1", "test2"), NOW.plusSeconds(600), PROFILE);
    }

    @Test void originalOwnershipIsRecoveredBeforeAssociatedCurrentCommand() {
        var f = new Fixture();
        var command = f.commands.current(f.document.get(), f.document.get().tenants().getFirst(), "200", 1, null);
        var previous = f.intent.get();
        f.intent.set(new DdcTenantIngressIntentBO(1, "test", "test1", previous.host(), previous.authHost(), "create", null,
                "admin-subject", null, "200", 1, f.commands.digest(command), f.commands.canonical(command), 1, false, 0));
        assertThat(f.deliver()).isTrue();
        var order = inOrder(f.client);
        order.verify(f.client).executeIdentity(argThat(c -> c.changeId().equals("200") && c.originChangeId().equals("200")), eq("IDENTITY"));
        order.verify(f.client).executeIdentity(argThat(c -> c.changeId().equals("100") && c.originChangeId().equals("200")), eq("IDENTITY"));
        assertThat(f.rows.get("ORIGIN_IDENTITY").requestDigest()).isEqualTo(f.commands.digest(command));
    }

    @Test void identityAndClientsProofMismatchIsDurableFailure() {
        var f = new Fixture();
        when(f.receipts.readIdentity(any(), anyString(), eq("CLIENTS"))).thenReturn(new DdcTenantIngressOwnerReceiptCodec.IdentityReceiptBO("43", "admin-subject"));
        assertThat(f.deliver()).isTrue();
        assertThat(f.task.getStatus()).isEqualTo("FAILED");
        assertThat(f.rows.get("CLIENTS").errorCode()).isEqualTo("TENANT_INGRESS_IDENTITY_RECEIPT_CONFLICT");
        verify(f.client, never()).executeAuthorization(any(), anyString(), anyString());
    }

    @Test void databaseTransactionAtEntryIsRejectedBeforeOwnerOrRead() {
        var f = new Fixture();
        assertThatThrownBy(() -> f.tx.execute(s -> f.deliver())).isInstanceOf(IllegalStateException.class)
                .hasMessage("TENANT_INGRESS_EXTERNAL_TRANSACTION_FORBIDDEN");
        verifyNoInteractions(f.items, f.client);
    }

    @Test void taskSummarySupportsHundredTenantDocumentsWithoutWorkloadTargets() {
        var f = new Fixture();
        var tenants = new ArrayList<>(f.document.get().tenants());
        for (int i = 1; i < 100; i++) tenants.add(new DdcTenantIngressDocumentBO.TenantBO("tenant" + i, "Tenant", "tenant" + i + ".stellar.k8s.internal.egon.top", true,
                new DdcTenantIngressDocumentBO.ProvisioningBO("create", "admin-subject", null), List.of("portal", "tianshu")));
        f.document.set(new DdcTenantIngressDocumentBO("test", "stellar.k8s.internal.egon.top", tenants, "{}", "a".repeat(64)));
        assertThat(f.deliver()).isTrue();
        assertThat(f.task.getPlatformEvidence().path("targets")).isEmpty();
        assertThat(f.task.getPlatformEvidence().path("phase").asText()).isEqualTo("PROVISIONING");
    }

    static final class Fixture {
        final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        final TenantIngressMaterialCodec codec = new TenantIngressMaterialCodec(json);
        final DdcConfigItemRepository items = mock(DdcConfigItemRepository.class);
        final DdcPublishTaskRepository tasks = mock(DdcPublishTaskRepository.class);
        final DdcTenantIngressManagementRepository management = mock(DdcTenantIngressManagementRepository.class);
        final DdcTenantIngressProvisionCommandFactory commands = new DdcTenantIngressProvisionCommandFactory(json);
        final DdcTenantIngressProvisioningClient client = mock(DdcTenantIngressProvisioningClient.class);
        final DdcTenantIngressOwnerReceiptCodec receipts = mock(DdcTenantIngressOwnerReceiptCodec.class);
        final DdcTenantIngressMaterialFactory materials = mock(DdcTenantIngressMaterialFactory.class);
        final DdcTenantIngressAcceptedMaterialReader accepted = mock(DdcTenantIngressAcceptedMaterialReader.class);
        final TransactionalOutbox outbox = mock(TransactionalOutbox.class);
        final TransactionTemplate tx = new TransactionTemplate(new LocalTransactions());
        final AtomicReference<DdcTenantIngressDocumentBO> document = new AtomicReference<>(new DdcTenantIngressDocumentBO("test", "stellar.k8s.internal.egon.top", List.of(
                new DdcTenantIngressDocumentBO.TenantBO("test1", "Test", "test1.stellar.k8s.internal.egon.top", true,
                        new DdcTenantIngressDocumentBO.ProvisioningBO("create", "admin-subject", null), List.of("portal", "tianshu"))), "{}", "a".repeat(64)));
        final AtomicReference<DdcTenantIngressDesiredBO> desired = new AtomicReference<>(new DdcTenantIngressDesiredBO(1, 10, 1, "100", "{}", "b".repeat(64), "PUBLISHING", 1, 0));
        final AtomicReference<DdcTenantIngressIntentBO> intent = new AtomicReference<>();
        final Map<String, DdcTenantIngressStepBO> rows = new LinkedHashMap<>();
        final DdcConfigItemBO item = DdcConfigItemBO.builder().id(10L).tenantId(101L).publicId("config-public").publishedVersion(1L)
                .bizCode("xingyuan").env("test").appCode("tenant-ingress").resourceName("application.yml").namespace("platform-tenant-ingress").format("YAML").build();
        final DdcPublishTaskBO task = DdcPublishTaskBO.builder().id(20L).tenantId(101L).publicId("task-public").changeId("100").configItemId(10L)
                .configId("config-public").targetVersion(1L).attemptCount(1).bizCode("xingyuan").env("test").appCode("tenant-ingress")
                .resourceName("application.yml").namespace("platform-tenant-ingress").publishMode("ASYNC").status("PUBLISHING").version(0L).build();
        final DdcTenantIngressChangedEvent original = event(1);
        final DdcTenantIngressProvisioningService service;
        Fixture() {
            this(new DdcTenantIngressProvisioningProperties(false, null, null, null, null, null, Map.of()));
        }
        Fixture(DdcTenantIngressProvisioningProperties properties) {
            if (!properties.catalogGatedBindings().isEmpty()) {
                var current = document.get();
                var tenant = current.tenants().getFirst();
                document.set(new DdcTenantIngressDocumentBO(current.environment(), current.domainSuffix(), List.of(
                        new DdcTenantIngressDocumentBO.TenantBO(tenant.code(), tenant.name(), tenant.hostname(), true,
                                tenant.provisioning(), DdcTenantIngressCatalogGate.FULL_APPLICATIONS)), "{}", "a".repeat(64)));
            }
            var origin = commands.current(document.get(), document.get().tenants().getFirst(), "100", 1, null);
            intent.set(new DdcTenantIngressIntentBO(1,"test","test1","test1.stellar.k8s.internal.egon.top","auth-test1.stellar.k8s.internal.egon.top","create",null,"admin-subject",null,
                    "100",1,commands.digest(origin),commands.canonical(origin),1,false,0));
            task.setPlatformEvidence(json.createObjectNode().put("schemaVersion",1).put("kind","TENANT_INGRESS").set("targets",json.createArrayNode()));
            when(items.findForPublishByBizCodeAndEnvAndAppCodeAndResourceName(anyString(),anyString(),anyString(),anyString())).thenReturn(Optional.of(item));
            when(tasks.findForUpdateByChangeId(anyString())).thenReturn(Optional.of(task));
            when(management.desired(10,1)).thenAnswer(c -> Optional.of(desired.get()));
            when(management.lockIntents("test")).thenAnswer(c -> List.of(intent.get()));
            when(accepted.read(any())).thenAnswer(c -> document.get());
            when(management.steps(anyString())).thenAnswer(c -> List.copyOf(rows.values()));
            when(management.step(anyString(),anyString(),anyString())).thenAnswer(c -> Optional.ofNullable(rows.get(c.getArgument(2))));
            when(management.beginStep(anyString(),anyString(),anyString(),anyString())).thenAnswer(c -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                String name=c.getArgument(2); var previous=rows.get(name);
                if(previous!=null && !"FAILED".equals(previous.state()))return previous;
                var step=new DdcTenantIngressStepBO(rows.size()+1,"100","test1",name,c.getArgument(3),"PENDING",null,null,0);
                rows.put(name,step);return step;
            });
            when(management.completeStep(any(),anyString())).thenAnswer(c -> finish(c.getArgument(0),"SUCCEEDED",c.getArgument(1),null));
            when(management.failStep(any(),anyString())).thenAnswer(c -> finish(c.getArgument(0),"FAILED",null,c.getArgument(1)));
            when(management.changeDesiredState(any(),anyString(),anyInt())).thenAnswer(c -> {
                var d=desired.get();var next=new DdcTenantIngressDesiredBO(d.id(),d.configItemId(),d.revision(),d.changeId(),d.material(),d.digest(),c.getArgument(1),c.getArgument(2),d.version()+1);
                desired.set(next);return next;
            });
            when(management.attachIdentity(any(),anyLong())).thenAnswer(c -> {
                var p=intent.get();intent.set(new DdcTenantIngressIntentBO(p.id(),p.environment(),p.code(),p.host(),p.authHost(),p.mode(),p.requestedAdoptId(),p.initialAdminSubject(),c.getArgument(1),p.originChangeId(),p.originRevision(),p.originDigest(),p.originDefinition(),p.fence(),p.revoked(),p.version()+1));return intent.get();
            });
            when(management.updateTask(any(),anyString(),any(),nullable(String.class),any())).thenAnswer(c -> {
                task.setStatus(c.getArgument(1)).setPlatformEvidence(c.getArgument(2)).setFailureStage(c.getArgument(3)).setVersion(task.getVersion()+1);return true;
            });
            when(client.executeIdentity(any(),anyString())).thenAnswer(c -> { assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();return "IDENTITY".equals(c.getArgument(1))?"id-receipt":"client-receipt"; });
            when(client.executeAuthorization(any(),anyString(),nullable(String.class))).thenAnswer(c -> { assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();return "auth-receipt"; });
            when(client.executeAuthorization(any(), anyString(), anyString(), eq(PROFILE))).thenAnswer(c -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                return "auth-v2-receipt";
            });
            when(receipts.readIdentity(any(),anyString(),anyString())).thenReturn(new DdcTenantIngressOwnerReceiptCodec.IdentityReceiptBO("42","admin-subject"));
            when(materials.prepared(anyString(),any(),any(),anyLong(),anyString())).thenReturn(json.createObjectNode().put("identityTenantId","42"));
            doAnswer(c -> {assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();return null;}).when(outbox).enqueue(any(OutboxMessage.class));
            var registry=mock(DdcTenantRegistry.class);when(registry.requireByIdentityTenantId("7")).thenReturn(DdcTenantBindingDTO.builder().tenantId(101L).identityTenantId("7").enabled(true).build());
            service=new DdcTenantIngressProvisioningService(items,tasks,management,commands,client,receipts,materials,accepted,tx,json,codec,
                    Clock.fixed(NOW,ZoneOffset.UTC),registry,new DdcTenantIngressControlProperties(7L),outbox,properties);
        }
        DdcTenantIngressStepBO finish(DdcTenantIngressStepBO s,String state,String result,String error){
            var next=new DdcTenantIngressStepBO(s.id(),s.changeId(),s.code(),s.step(),s.requestDigest(),state,result,error,s.version()+1);rows.put(s.step(),next);return next;
        }
        DdcTenantIngressChangedEvent event(int attempt){return new DdcTenantIngressChangedEvent(DdcTenantIngressChangedEvent.eventId(101,"100",attempt,"test1"),1,"test","test1","1",Instant.parse("2026-12-02T10:00:00Z"));}
        boolean deliver(){return deliver(event(desired.get().attempt()));}
        boolean deliver(DdcTenantIngressChangedEvent event){
            MDC.put("tenantId","101");MDC.put("userId","system:outbox:"+event.eventId());return service.reconcile(event);
        }
        DdcTenantIngressChangedEvent continuation() {
            return new DdcTenantIngressChangedEvent(DdcTenantIngressChangedEvent.catalogContinuationId(101, "100", 1, 1, "test1"),
                    1, "test", "test1", "1", NOW);
        }
        void release() {
            finish(rows.get("CATALOG_GATE"), "SUCCEEDED",
                    DdcTenantIngressCatalogGate.releaseReceipt(codec, continuation().eventId(), 1, PROFILE), null);
        }
        void retry(){var d=desired.get();task.setStatus("PUBLISHING").setAttemptCount(d.attempt()+1);desired.set(new DdcTenantIngressDesiredBO(d.id(),d.configItemId(),d.revision(),d.changeId(),d.material(),d.digest(),"PUBLISHING",d.attempt()+1,d.version()+1));}
    }
    static final class LocalTransactions extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction(){return new Object();}
        @Override protected void doBegin(Object tx,TransactionDefinition d){}
        @Override protected void doCommit(DefaultTransactionStatus s){}
        @Override protected void doRollback(DefaultTransactionStatus s){}
    }
}
