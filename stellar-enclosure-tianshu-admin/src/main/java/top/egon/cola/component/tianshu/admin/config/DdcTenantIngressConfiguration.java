package top.egon.cola.component.tianshu.admin.config;

import jakarta.servlet.ServletException;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.Valve;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.RemoteIpValve;
import org.apache.catalina.valves.ValveBase;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO;
import top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.component.tianshu.admin.service.config.DdcTenantIngressLeaseService;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressProperties;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressReceiverEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotLeaseSource;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotLeaseStore;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotPoller;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressTransportVO;

import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;

@Slf4j
@Configuration(value = "ddcTenantIngressConfiguration", proxyBeanMethods = false)
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
@EnableConfigurationProperties(DdcTenantIngressProperties.class)
public class DdcTenantIngressConfiguration {
    @Bean("ddcTenantIngressConnectorCustomizer")
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> connector(
            TenantIngressProperties properties, ServerProperties serverProperties) {
        if (properties.getReceiver() != TenantIngressReceiverEnum.TIANSHU
                || serverProperties.getForwardHeadersStrategy() != ServerProperties.ForwardHeadersStrategy.NONE) {
            throw new IllegalStateException("TIANSHU_TENANT_INGRESS_TRANSPORT_INVALID");
        }
        return new TenantIngressConnectorCustomizer();
    }

    private static final class TenantIngressConnectorCustomizer
            implements WebServerFactoryCustomizer<TomcatServletWebServerFactory>, Ordered {
        @Override
        public int getOrder() {
            return Ordered.LOWEST_PRECEDENCE;
        }

        @Override
        public void customize(TomcatServletWebServerFactory factory) {
            if (factory.getEngineValves().stream().anyMatch(RemoteIpValve.class::isInstance)) {
                throw new IllegalStateException("TIANSHU_TENANT_INGRESS_REMOTE_IP_VALVE_FORBIDDEN");
            }
            var connector = new Connector();
            connector.setPort(TenantIngressProperties.PORT);
            factory.addAdditionalConnectors(connector);
            var valves = new ArrayList<Valve>();
            valves.add(new ValveBase(true) {
                @Override
                public void invoke(Request request, Response response) throws IOException, ServletException {
                    var rawHost = request.getCoyoteRequest().getMimeHeaders().values("Host");
                    TenantIngressTransportVO.capture(request, request.getConnector() == connector,
                            request.getLocalPort(), request.getPeerAddr(), Collections.list(rawHost));
                    getNext().invoke(request, response);
                }
            });
            valves.addAll(factory.getEngineValves());
            factory.setEngineValves(valves);
        }
    }

    @Bean("ddcTenantIngressTopologyGuard")
    SmartInitializingSingleton topologyGuard(
            @Qualifier("egon.cola.component.mybatis-plus.sharding-top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties")
            EgonColaShardingProperties sharding,
            @Qualifier("egonColaRoutingProfiles") Map<String, EgonColaRoutingProfileBO> profiles,
            @Qualifier("ddcTenantRegistry") DdcTenantRegistry tenants, DdcTenantIngressProperties properties) {
        return () -> {
            DdcTenantIngressPersistenceGuard.requireRoutes(sharding, profiles);
            tenants.requireByIdentityTenantId(properties.controlOwnerIdentityTenantId().toString());
        };
    }

    @Bean("ddcTenantIngressTransactionTemplate")
    public TransactionTemplate authorityTransaction(@Qualifier("transactionManager") PlatformTransactionManager manager) {
        var transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.setReadOnly(true);
        transaction.setTimeout(3);
        return transaction;
    }

    @Bean("ddcTenantIngressClock")
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean("ddcTenantIngressLocalLeaseSource")
    TenantIngressSnapshotLeaseSource localLeaseSource(
            @Qualifier("ddcTenantIngressLeaseService") DdcTenantIngressLeaseService service) {
        return request -> service.resolve(request, DdcTenantIngressProperties.LOCAL_APPS);
    }

    @Bean("ddcTenantIngressInfoContributor")
    InfoContributor tenantIngressInfo(TenantIngressSnapshotLeaseStore store, TenantIngressSnapshotPoller poller) {
        return builder -> builder.withDetail("tenantIngress", Map.of(
                "ready", store.isReady(),
                "instanceId", poller.instanceId(),
                "preloaded", store.preloaded()));
    }
}
