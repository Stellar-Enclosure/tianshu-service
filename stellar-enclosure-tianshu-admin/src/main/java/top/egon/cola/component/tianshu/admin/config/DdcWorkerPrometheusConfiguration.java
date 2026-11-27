package top.egon.cola.component.tianshu.admin.config;

import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(value = "ddcWorkerPrometheusConfiguration", proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "stellar.worker.prometheus", name = "enabled", havingValue = "true")
class DdcWorkerPrometheusConfiguration {

    @Bean(name = "ddcWorkerPrometheusMeterRegistry", destroyMethod = "close")
    PrometheusMeterRegistry meterRegistry() {
        var registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        new JvmMemoryMetrics().bindTo(registry);
        new JvmThreadMetrics().bindTo(registry);
        new ProcessorMetrics().bindTo(registry);
        new UptimeMetrics().bindTo(registry);
        return registry;
    }

    @Bean(name = "ddcWorkerPrometheusEndpoint", destroyMethod = "close")
    DdcWorkerPrometheusEndpoint prometheusEndpoint(
            @Qualifier("ddcWorkerPrometheusMeterRegistry") PrometheusMeterRegistry registry,
            @Value("${management.server.address:0.0.0.0}") String address,
            @Value("${management.server.port:9090}") int port) throws IOException {
        return new DdcWorkerPrometheusEndpoint(registry, new InetSocketAddress(address, port));
    }
}
