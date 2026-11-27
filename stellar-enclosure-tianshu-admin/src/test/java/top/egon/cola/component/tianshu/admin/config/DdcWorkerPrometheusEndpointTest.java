package top.egon.cola.component.tianshu.admin.config;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

class DdcWorkerPrometheusEndpointTest {

    @Test
    void remainsClosedUnlessExplicitlyEnabled() {
        try (var context = new AnnotationConfigApplicationContext(DdcWorkerPrometheusConfiguration.class)) {
            assertThat(context.getBeansOfType(DdcWorkerPrometheusEndpoint.class)).isEmpty();
        }
    }

    @Test
    void exposesNativeActuatorScrapeWithoutAWebApplicationContext() throws Exception {
        try (var context = new AnnotationConfigApplicationContext()) {
            TestPropertyValues.of(
                    "stellar.worker.prometheus.enabled=true",
                    "management.server.port=0",
                    "management.server.address=127.0.0.1").applyTo(context);
            context.register(DdcWorkerPrometheusConfiguration.class);
            context.refresh();
            var endpoint = context.getBean(DdcWorkerPrometheusEndpoint.class);
            String base = "http://127.0.0.1:" + endpoint.port();
            try (var client = HttpClient.newHttpClient()) {
                var scrape = client.send(HttpRequest.newBuilder(URI.create(base + "/actuator/prometheus")).build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(scrape.statusCode()).isEqualTo(200);
                assertThat(scrape.headers().firstValue("Content-Type")).hasValueSatisfying(
                        mime -> assertThat(mime).contains("text/plain"));
                assertThat(scrape.body()).contains("jvm_memory_used_bytes", "process_uptime_seconds");
                for (String path : new String[]{"/actuator/prometheus/suffix", "/api/v1/tianshu/apps"}) {
                    var missing = client.send(HttpRequest.newBuilder(URI.create(base + path)).build(),
                            HttpResponse.BodyHandlers.discarding());
                    assertThat(missing.statusCode()).isEqualTo(404);
                }
            }
        }
    }
}
