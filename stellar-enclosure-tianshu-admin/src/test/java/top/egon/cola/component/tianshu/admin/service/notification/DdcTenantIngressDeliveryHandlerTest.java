package top.egon.cola.component.tianshu.admin.service.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.outbox.delivery.*;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressControlProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.*;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisioningService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DdcTenantIngressDeliveryHandlerTest {
    static final jakarta.validation.ValidatorFactory VALIDATORS=Validation.buildDefaultValidatorFactory();
    static final ObjectMapper JSON=new ObjectMapper().findAndRegisterModules();
    final DdcTenantIngressProvisioningService service=mock(DdcTenantIngressProvisioningService.class);
    final DdcTenantRegistry tenants=mock(DdcTenantRegistry.class);
    final DdcTenantIngressDeliveryHandler handler=new DdcTenantIngressDeliveryHandler(JSON,new ValidationUtils(VALIDATORS.getValidator()),
            tenants,new DdcTenantContextExecutor(),new StaticListableBeanFactory(Map.of("ddcTenantIngressProvisioningService",service))
            .getBeanProvider(DdcTenantIngressProvisioningService.class),new DdcTenantIngressControlProperties(7L));
    @AfterEach void clear(){MDC.clear();}
    @AfterAll static void close(){VALIDATORS.close();}

    @Test void fixedOwnerIsDerivedFromRegistryAndCallerContextRestored() throws Exception {
        when(tenants.requireByIdentityTenantId("7")).thenReturn(new DdcTenantBindingDTO(101L,"7",true));
        when(service.reconcile(any())).thenAnswer(c->{assertThat(MDC.get("tenantId")).isEqualTo("101");assertThat(MDC.get("userId")).isEqualTo("system:outbox:"+event().eventId());return false;});
        MDC.put("tenantId","999");MDC.put("userId","caller");
        assertThat(handler.deliver(context(payload(),"101","1",event().eventId())).kind()).isEqualTo(DeliveryResult.Kind.SUCCESS);
        assertThat(MDC.get("tenantId")).isEqualTo("999");assertThat(MDC.get("userId")).isEqualTo("caller");
        verify(service).reconcile(event());
    }
    @Test void exactPayloadConstraintsAndMatchingEnvelopeAreRequired() throws Exception {
        String body=payload();
        for(String invalid:List.of(body+" {}",body.replace("\"schemaVersion\":1","\"schemaVersion\":1,\"schemaVersion\":1"),
                body.replace("\"schemaVersion\":1","\"schemaVersion\":\"1\""),
                body.substring(0,body.length()-1)+",\"secret\":\"not-accepted\"}",
                body.replace("\"test1\"","\"auth-test1\""),
                body.replace("\"1\"","\"9223372036854775808\""),
                body.replace("2026-12-02T10:00:00Z","wrongZ"))) {
            assertThat(handler.deliver(context(invalid,"101","1",event().eventId())).kind()).isEqualTo(DeliveryResult.Kind.PERMANENT_FAILURE);
        }
        assertThat(handler.deliver(context(body,"101","2",event().eventId())).kind()).isEqualTo(DeliveryResult.Kind.PERMANENT_FAILURE);
        assertThat(handler.deliver(context(body,"101","1","wrong-id")).kind()).isEqualTo(DeliveryResult.Kind.PERMANENT_FAILURE);
        verifyNoInteractions(service,tenants);
    }
    @Test void headerCannotSelectAConfiguredButDifferentOwner() throws Exception {
        when(tenants.requireByIdentityTenantId("7")).thenReturn(new DdcTenantBindingDTO(101L,"7",true));
        assertThat(handler.deliver(context(payload(),"999","1",event().eventId())).kind()).isEqualTo(DeliveryResult.Kind.PERMANENT_FAILURE);
        verifyNoInteractions(service);
    }
    @Test void technicalFailureRetriesWithoutEchoingSensitiveFailure() throws Exception {
        when(tenants.requireByIdentityTenantId("7")).thenReturn(new DdcTenantBindingDTO(101L,"7",true));
        when(service.reconcile(any())).thenThrow(new IllegalStateException("sensitive-secret"));
        var result=handler.deliver(context(payload(),"101","1",event().eventId()));
        assertThat(result.kind()).isEqualTo(DeliveryResult.Kind.RETRYABLE_FAILURE);
        assertThat(result.toString()).doesNotContain("sensitive-secret");assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }
    @Test void temporarilyUnavailableControlMappingRetainsTechnicalRetry() throws Exception {
        when(tenants.requireByIdentityTenantId("7")).thenThrow(new IllegalArgumentException("TENANT_IDENTITY_UNREGISTERED"));
        assertThat(handler.deliver(context(payload(),"101","1",event().eventId())).kind()).isEqualTo(DeliveryResult.Kind.RETRYABLE_FAILURE);
        verifyNoInteractions(service);
    }
    @Test void routeRegistrationIsAvailableWhenNetworkServiceIsAbsent() {
        var empty=new DdcTenantIngressDeliveryHandler(JSON,new ValidationUtils(VALIDATORS.getValidator()),tenants,new DdcTenantContextExecutor(),
                new StaticListableBeanFactory().getBeanProvider(DdcTenantIngressProvisioningService.class),new DdcTenantIngressControlProperties(7L));
        var registry=new DeliveryHandlerRegistry(List.of(empty));
        assertThat(registry.required(DdcTenantIngressChangedEvent.CHANNEL)).isSameAs(empty);
        registry.required(DdcTenantIngressChangedEvent.CHANNEL).validateDestination("test/test1");
        assertThatThrownBy(()->empty.validateDestination("prod/test1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->empty.validateDestination("test/test1/extra")).isInstanceOf(IllegalArgumentException.class);
    }
    static DdcTenantIngressChangedEvent event(){return new DdcTenantIngressChangedEvent(DdcTenantIngressChangedEvent.eventId(101,"change-1",1,"test1"),1,"test","test1","1",Instant.parse("2026-12-02T10:00:00Z"));}
    static String payload() throws Exception{return JSON.writeValueAsString(event());}
    static DeliveryContext context(String body,String owner,String schema,String id){return new DeliveryContext(id,DdcTenantIngressChangedEvent.CHANNEL,"test/test1",body,"application/json",schema,
            Map.of("tenantId",owner,"eventType",DdcTenantIngressChangedEvent.CHANNEL),null,1,10,Instant.now().plusSeconds(60));}
}
