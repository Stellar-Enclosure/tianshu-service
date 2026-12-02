package top.egon.cola.component.tianshu.admin.service.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.outbox.delivery.DeliveryContext;
import top.egon.cola.component.outbox.delivery.DeliveryHandler;
import top.egon.cola.component.outbox.delivery.DeliveryResult;
import top.egon.cola.component.tianshu.admin.model.event.DdcTenantIngressChangedEvent;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressControlProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisioningService;
import top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Registered in Admin for enqueue validation; only the publisher worker may claim this channel. */
@Slf4j
@Component("ddcTenantIngressDeliveryHandler")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressDeliveryHandler implements DeliveryHandler {
    @Qualifier("jacksonObjectMapper") private final ObjectMapper json;
    @Qualifier("egonColaValidationUtils") private final ValidationUtils validation;
    @Qualifier("ddcTenantRegistry") private final DdcTenantRegistry tenants;
    @Qualifier("ddcTenantContextExecutor") private final DdcTenantContextExecutor contexts;
    @Qualifier("ddcTenantIngressProvisioningService") private final ObjectProvider<DdcTenantIngressProvisioningService> provisioning;
    private final DdcTenantIngressControlProperties control;

    @Override public String channel() { return DdcTenantIngressChangedEvent.CHANNEL; }
    @Override public void validateDestination(String destination) {
        if (destination == null || !destination.matches("test/[a-z][a-z0-9]*(?:-[a-z0-9]+)*")
                || destination.length() > 37) throw invalid();
    }
    @Override public DeliveryResult deliver(DeliveryContext context) {
        final DdcTenantIngressChangedEvent event;
        try {
            event = parse(context);
        } catch (java.io.IOException | ConstraintViolationException | IllegalArgumentException failure) {
            return DeliveryResult.permanentFailure("TENANT_INGRESS_EVENT_INVALID", "invalid tenant ingress event");
        }
        final DdcTenantContextDTO owner;
        try {
            var configured = tenants.requireByIdentityTenantId(control.controlOwnerIdentityTenantId().toString());
            owner = new DdcTenantContextDTO(configured.getTenantId(), configured.getIdentityTenantId(), "system:outbox:" + event.eventId());
        } catch (RuntimeException unavailable) {
            return DeliveryResult.retryableFailure("TENANT_INGRESS_CONTROL_OWNER_UNAVAILABLE", "control owner unavailable");
        }
        if (!Long.toString(owner.tenantId()).equals(context.headers().get("tenantId"))) {
            return DeliveryResult.permanentFailure("TENANT_INGRESS_EVENT_INVALID", "invalid tenant ingress event");
        }
        try {
            contexts.call(owner, () -> provisioning.getObject().reconcile(event));
            // A stale hint and a durably recorded owner failure both finish technical delivery, never publish success.
            return DeliveryResult.success();
        } catch (RuntimeException unavailable) {
            log.warn("Tenant ingress delivery unavailable; eventId={}, failureType={}", event.eventId(), unavailable.getClass().getSimpleName());
            return DeliveryResult.retryableFailure("TENANT_INGRESS_DELIVERY_RETRY", "tenant ingress reconciliation unavailable");
        }
    }
    private DdcTenantIngressChangedEvent parse(DeliveryContext context) throws java.io.IOException {
        if (context == null || !channel().equals(context.channel()) || !"1".equals(context.schemaVersion())
                || !"application/json".equals(context.contentType()) || context.headers() == null || context.payload() == null
                || context.payload().getBytes(StandardCharsets.UTF_8).length > 4096) throw invalid();
        validateDestination(context.destination());
        var tree = DdcConfigCanonicalJson.parse(context.payload().getBytes(StandardCharsets.UTF_8));
        if (!tree.isObject() || tree.size() != 6 || !tree.path("schemaVersion").isInt() || tree.path("schemaVersion").intValue() != 1) throw invalid();
        for (String field : List.of("eventId", "environment", "bindingCode", "desiredRevision", "occurredAt")) {
            if (!tree.path(field).isTextual()) throw invalid();
        }
        // Enforce exact scalar syntax before the single Jakarta input-constraint boundary.
        if (!tree.path("eventId").textValue().matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !tree.path("desiredRevision").textValue().matches("[1-9][0-9]{0,18}")
                || Long.parseLong(tree.path("desiredRevision").textValue()) <= 0
                || !tree.path("occurredAt").textValue().endsWith("Z")) throw invalid();
        try { Instant.parse(tree.path("occurredAt").textValue()); }
        catch (java.time.DateTimeException malformed) { throw invalid(); }
        var event = json.treeToValue(tree, DdcTenantIngressChangedEvent.class);
        validation.validate(event);
        if (!Objects.equals(event.eventId(), context.messageId()) || !"test".equals(event.environment())
                || !Objects.equals(event.environment() + "/" + event.bindingCode(), context.destination())
                || !channel().equals(context.headers().get("eventType"))) throw invalid();
        return event;
    }
    private static IllegalArgumentException invalid() { return new IllegalArgumentException("TENANT_INGRESS_EVENT_INVALID"); }
}
