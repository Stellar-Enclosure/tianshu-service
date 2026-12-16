package top.egon.cola.component.tianshu.admin.modeling;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import top.egon.cola.component.outbox.migration.OutboxManagedDdlInitializer;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerificationException;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanVerifiedJwtVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Configuration(value = "tianshuModelingConfiguration", proxyBeanMethods = false)
public class TianshuModelingConfiguration {

    private static final String DATA_SCOPE_APP_CODES = "tianshu,tianxuan";

    @Bean("tianshuModelingSecurityFilterChain")
    @Order(Ordered.HIGHEST_PRECEDENCE + 10)
    SecurityFilterChain tianshuModelingSecurityFilterChain(
            HttpSecurity http,
            ObjectProvider<TianquanJwtVerifier> jwtVerifierProvider,
            ObjectProvider<TianquanDataScopeProvider> dataScopeProvider,
            ObjectProvider<TianquanAuthProperties> authPropertiesProvider) throws Exception {
        return http
                .securityMatcher("/api/v1/tianshu/modeling/**")
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .addFilterBefore(
                        new TianshuModelingDataScopeFilter(jwtVerifierProvider, dataScopeProvider, authPropertiesProvider),
                        AnonymousAuthenticationFilter.class)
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

    static final class TianshuModelingDataScopeFilter extends OncePerRequestFilter {

        private final ObjectProvider<TianquanJwtVerifier> jwtVerifierProvider;
        private final ObjectProvider<TianquanDataScopeProvider> dataScopeProvider;
        private final ObjectProvider<TianquanAuthProperties> authPropertiesProvider;
        private final ObjectMapper objectMapper = new ObjectMapper();

        TianshuModelingDataScopeFilter(
                ObjectProvider<TianquanJwtVerifier> jwtVerifierProvider,
                ObjectProvider<TianquanDataScopeProvider> dataScopeProvider,
                ObjectProvider<TianquanAuthProperties> authPropertiesProvider) {
            this.jwtVerifierProvider = jwtVerifierProvider;
            this.dataScopeProvider = dataScopeProvider;
            this.authPropertiesProvider = authPropertiesProvider;
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest request,
                HttpServletResponse response,
                FilterChain filterChain) throws ServletException, IOException {
            if (TianquanDataScopeContext.currentActor() != null) {
                filterChain.doFilter(request, response);
                return;
            }
            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || !authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
                filterChain.doFilter(request, response);
                return;
            }
            String token = authHeader.substring(7).trim();
            if (token.isEmpty()) {
                filterChain.doFilter(request, response);
                return;
            }

            TianquanMeDataScopeVO meDataScope = null;
            TianquanJwtVerifier verifier = jwtVerifierProvider != null ? jwtVerifierProvider.getIfAvailable() : null;
            if (verifier != null && verifier.isTianquanJwt(token)) {
                final TianquanVerifiedJwtVO verified;
                try {
                    verified = verifier.verifyAccessToken(token);
                } catch (TianquanJwtVerificationException ex) {
                    writeError(response, HttpServletResponse.SC_UNAUTHORIZED, ex.getMessage());
                    return;
                }
                if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS) {
                    long tenantId = parseHeaderLong(request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID), 1L);
                    String tenantCode = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_CODE);
                    meDataScope = TianquanMeDataScopeVO.serviceAll(
                            tenantId, tenantCode == null ? "" : tenantCode.trim(), verified.clientId());
                } else {
                    meDataScope = loadUserDataScope(token, response);
                    if (response.isCommitted()) {
                        return;
                    }
                }
            } else {
                meDataScope = loadUserDataScope(token, response);
                if (response.isCommitted()) {
                    return;
                }
            }

            try (TianquanDataScopeContext.ScopeToken ignored =
                         meDataScope != null ? TianquanDataScopeContext.openActor(meDataScope) : null) {
                filterChain.doFilter(request, response);
            }
        }

        private TianquanMeDataScopeVO loadUserDataScope(String token, HttpServletResponse response) throws IOException {
            TianquanDataScopeProvider provider = dataScopeProvider != null ? dataScopeProvider.getIfAvailable() : null;
            if (provider == null) {
                return null;
            }
            try {
                return provider.load(token, DATA_SCOPE_APP_CODES).orElse(null);
            } catch (RuntimeException ex) {
                TianquanAuthProperties props = authPropertiesProvider != null
                        ? authPropertiesProvider.getIfAvailable()
                        : null;
                boolean failClosed = props == null || props.getDataScope().isFailClosed();
                if (failClosed) {
                    log.warn("Failed to resolve Tianquan DataScope for modeling request (failClosed=true): {}", ex.getMessage());
                    writeError(response, HttpServletResponse.SC_FORBIDDEN, "无法获取天权数据权限快照");
                    return null;
                }
                log.warn("Failed to resolve Tianquan DataScope for modeling request (failClosed=false): {}", ex.getMessage());
                return null;
            }
        }

        private static long parseHeaderLong(String raw, long defaultVal) {
            if (raw == null || raw.isBlank()) {
                return defaultVal;
            }
            try {
                return Long.parseLong(raw.trim());
            } catch (NumberFormatException ignored) {
                return defaultVal;
            }
        }

        private void writeError(HttpServletResponse response, int status, String message) throws IOException {
            response.setStatus(status);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("code", status);
            body.put("message", message);
            body.put("data", null);
            response.getWriter().write(objectMapper.writeValueAsString(body));
            response.flushBuffer();
        }
    }
}
