package top.egon.cola.component.tianshu.admin.modeling;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

@Slf4j
@Component("tianshuTenantBootstrapConsumer")
@ConditionalOnProperty(prefix = "tianshu.modeling.rabbitmq", name = "enabled", havingValue = "true")
public class TianshuTenantBootstrapConsumer {

    private final TianshuModelingService modelingService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public TianshuTenantBootstrapConsumer(@Qualifier("tianshuModelingService") TianshuModelingService modelingService) {
        this.modelingService = modelingService;
    }

    @RabbitListener(queues = "${tianshu.modeling.rabbitmq.queue:tianshu.tenant.bootstrap.queue}")
    @SuppressWarnings("unchecked")
    public void onTenantBootstrap(String rawPayload) {
        try {
            Map<String, Object> event = objectMapper.readValue(rawPayload, new TypeReference<>() {});
            Object tenantObj = event.get("tenant");
            if (!(tenantObj instanceof Map<?, ?> rawTenant)) {
                log.warn("Ignoring tenant bootstrap event without tenant payload");
                return;
            }
            Map<String, Object> tenant = (Map<String, Object>) rawTenant;
            long tenantId = tenant.get("tenantId") instanceof Number n ? n.longValue() : 0L;
            if (tenantId <= 0) {
                return;
            }
            Long operatorUserId = null;
            if (event.get("operator") instanceof Map<?, ?> rawOp && rawOp.get("userId") instanceof Number n) {
                operatorUserId = n.longValue();
            }
            Map<String, Integer> derived = modelingService.deriveTenantMasterData(tenantId, operatorUserId, null);
            log.info("Consumed tenant bootstrap eventId={} for tenantId={} (code={}); derived modeling master data={}",
                    event.get("eventId"), tenantId, tenant.get("tenantCode"), derived);
        } catch (Exception ex) {
            log.error("Failed to process tenant bootstrap event in Tianshu modeling consumer: {}", ex.getMessage(), ex);
        }
    }
}
