package top.egon.cola.component.tianshu.admin.modeling;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import top.egon.cola.component.outbox.migration.OutboxManagedDdlInitializer;

import javax.sql.DataSource;

@Slf4j
@Configuration(value = "tianshuModelingConfiguration", proxyBeanMethods = false)
public class TianshuModelingConfiguration {

    @Bean("tianshuModelingSecurityFilterChain")
    @Order(Ordered.HIGHEST_PRECEDENCE + 10)
    SecurityFilterChain tianshuModelingSecurityFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher("/api/v1/tianshu/modeling/**")
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    @Bean("tianshuModelingJdbcTemplate")
    JdbcTemplate tianshuModelingJdbcTemplate(
            @Qualifier("outboxManagedDdlInitializer") ObjectProvider<OutboxManagedDdlInitializer> outboxDdlInitializer,
            @Qualifier("egonColaShardingRouteFingerprint") ObjectProvider<String> routeFingerprint,
            @Qualifier("dataSource") ObjectProvider<DataSource> primaryDataSource) {
        OutboxManagedDdlInitializer initializer = outboxDdlInitializer.getIfAvailable();
        String fingerprint = routeFingerprint.getIfAvailable();
        if (initializer != null && fingerprint != null && !fingerprint.isBlank()) {
            try {
                var physicals = initializer.physicalMetadataDataSources(fingerprint);
                DataSource physical = physicals.get("tianshu_single");
                if (physical == null && physicals.size() == 1) {
                    physical = physicals.values().iterator().next();
                }
                if (physical != null) {
                    log.info("Tianshu Enterprise Modeling bound to physical primary DataSource (bypassing ShardingSphere)");
                    return new JdbcTemplate(physical);
                }
            } catch (Exception ex) {
                log.warn("Falling back to default DataSource for Tianshu Enterprise Modeling: {}", ex.getMessage());
            }
        }
        DataSource fallback = primaryDataSource.getIfAvailable();
        if (fallback == null) {
            throw new IllegalStateException("No DataSource available for Tianshu Enterprise Modeling");
        }
        return new JdbcTemplate(fallback);
    }
}
