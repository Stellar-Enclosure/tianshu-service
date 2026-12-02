package top.egon.cola.component.tianshu.admin.config;

import org.apache.catalina.valves.RemoteIpValve;
import org.junit.jupiter.api.Test;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.web.server.autoconfigure.ServerProperties.ForwardHeadersStrategy;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressProperties;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressReceiverEnum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DdcTenantIngressConnectorTest {
    private final DdcTenantIngressConfiguration configuration = new DdcTenantIngressConfiguration();
    private final TenantIngressProperties ingress = new TenantIngressProperties();

    DdcTenantIngressConnectorTest() {
        ingress.setEnabled(true);
        ingress.setReceiver(TenantIngressReceiverEnum.TIANSHU);
    }

    @Test
    void rejectsAnAbsentOrNativeForwardingStrategy() {
        assertThatThrownBy(() -> configuration.connector(ingress, new ServerProperties()))
                .hasMessage("TIANSHU_TENANT_INGRESS_TRANSPORT_INVALID");
        assertThatThrownBy(() -> configuration.connector(ingress, strategy(ForwardHeadersStrategy.NATIVE)))
                .hasMessage("TIANSHU_TENANT_INGRESS_TRANSPORT_INVALID");
        assertThatThrownBy(() -> configuration.connector(ingress, strategy(ForwardHeadersStrategy.FRAMEWORK)))
                .hasMessage("TIANSHU_TENANT_INGRESS_TRANSPORT_INVALID");
    }

    @Test
    void rejectsAnExistingRemoteIpValveEvenWithNoForwardingStrategy() {
        var factory = new TomcatServletWebServerFactory();
        factory.addEngineValves(new RemoteIpValve());
        var connector = configuration.connector(ingress, strategy(ForwardHeadersStrategy.NONE));
        assertThatThrownBy(() -> connector.customize(factory)).hasMessage("TIANSHU_TENANT_INGRESS_REMOTE_IP_VALVE_FORBIDDEN");
        assertThat(factory.getAdditionalConnectors()).isEmpty();
    }

    @Test
    void installsOneDedicatedConnectorWhenForwardingIsExplicitlyDisabled() {
        var factory = new TomcatServletWebServerFactory();
        configuration.connector(ingress, strategy(ForwardHeadersStrategy.NONE)).customize(factory);
        assertThat(factory.getAdditionalConnectors()).singleElement().satisfies(connector ->
                assertThat(connector.getPort()).isEqualTo(18128));
        assertThat(factory.getEngineValves()).hasSize(1);
    }

    private static ServerProperties strategy(ForwardHeadersStrategy value) {
        var properties = new ServerProperties();
        properties.setForwardHeadersStrategy(value);
        return properties;
    }
}
