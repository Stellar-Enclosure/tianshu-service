package top.egon.cola.component.tianshu.admin.security.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressLeaseController;
import top.egon.cola.component.tianshu.admin.controller.config.DdcTenantIngressRoutePublicationController;
import top.egon.cola.component.tianshu.admin.security.management.DdcAdminAuthenticationEntryPoint;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressProperties;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressRequestContextVO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressRouteKindEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpAuthenticationToken;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpBearerAuthenticationFilter;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpEndpointAuthenticationPolicy;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpSecurityObservationFilter;
import top.egon.cola.platform.tianquan.shoubing.starter.security.ServiceAccessTokenVerifier;
import top.egon.cola.platform.tianquan.shoubing.starter.security.UserAccessTokenVerifier;

import java.util.List;

@Slf4j
@Configuration(value = "ddcTenantIngressSecurityConfiguration", proxyBeanMethods = false)
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
public class DdcTenantIngressSecurityConfiguration {
    @Bean("ddcTenantIngressConfigSecurityFilterChain")
    @Order(0)
    SecurityFilterChain configSecurity(HttpSecurity http) throws Exception {
        http.securityMatcher(request -> TenantIngressRequestContextVO.find(request)
                .map(context -> context.routeKind() == TenantIngressRouteKindEnum.PUBLIC_CONFIG).orElse(false));
        return stateless(http).authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll()).build();
    }

    @Bean("ddcTenantIngressLeaseSecurityFilterChain")
    @Order(0)
    SecurityFilterChain leaseSecurity(HttpSecurity http, DdcTenantIngressProperties properties,
            @Qualifier("userAccessTokenVerifier") UserAccessTokenVerifier users,
            @Qualifier("serviceAccessTokenVerifier") ServiceAccessTokenVerifier services,
            @Qualifier("idpSecurityObservationFilter") IdpSecurityObservationFilter observations,
            @Qualifier("jacksonObjectMapper") ObjectMapper mapper,
            @Qualifier("ddcAdminAuthenticationEntryPoint") DdcAdminAuthenticationEntryPoint errors) throws Exception {
        String path = DdcTenantIngressLeaseController.PATH;
        var policy = new IdpEndpointAuthenticationPolicy(List.of(), List.of(path), false);
        var bearer = new IdpBearerAuthenticationFilter(users, services, policy, mapper);
        http.securityMatcher(request -> path.equals(request.getRequestURI()));
        stateless(http).exceptionHandling(exception -> exception.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().access((authentication, context) -> {
                    var request = context.getRequest();
                    if (request.getLocalPort() == TenantIngressProperties.PORT || !"POST".equals(request.getMethod())
                            || !(authentication.get() instanceof IdpAuthenticationToken token) || !token.isAuthenticated()) {
                        return new AuthorizationDecision(false);
                    }
                    var caller = properties.authorizedCaller(token);
                    caller.ifPresent(binding -> request.setAttribute(DdcTenantIngressLeaseController.CALLER, binding));
                    return new AuthorizationDecision(caller.isPresent());
                }));
        http.addFilterBefore(bearer, AnonymousAuthenticationFilter.class);
        http.addFilterBefore(observations, IdpBearerAuthenticationFilter.class);
        return http.build();
    }

    @Bean("ddcTenantIngressRoutePublicationSecurityFilterChain")
    @Order(0)
    SecurityFilterChain routePublicationSecurity(HttpSecurity http, DdcTenantIngressProperties properties,
            @Qualifier("userAccessTokenVerifier") UserAccessTokenVerifier users,
            @Qualifier("serviceAccessTokenVerifier") ServiceAccessTokenVerifier services,
            @Qualifier("idpSecurityObservationFilter") IdpSecurityObservationFilter observations,
            @Qualifier("jacksonObjectMapper") ObjectMapper mapper,
            @Qualifier("ddcAdminAuthenticationEntryPoint") DdcAdminAuthenticationEntryPoint errors) throws Exception {
        String readPath = DdcTenantIngressRoutePublicationController.RESOLVE;
        String reportPath = DdcTenantIngressRoutePublicationController.REPORT;
        var policy = new IdpEndpointAuthenticationPolicy(List.of(), List.of(readPath, reportPath), false);
        var bearer = new IdpBearerAuthenticationFilter(users, services, policy, mapper);
        http.securityMatcher(request -> readPath.equals(request.getRequestURI()) || reportPath.equals(request.getRequestURI()));
        stateless(http).exceptionHandling(exception -> exception.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().access((authentication, context) -> {
                    var request = context.getRequest();
                    if (request.getLocalPort() == TenantIngressProperties.PORT || !"POST".equals(request.getMethod())
                            || !(authentication.get() instanceof IdpAuthenticationToken token) || !token.isAuthenticated()) {
                        return new AuthorizationDecision(false);
                    }
                    String scope = readPath.equals(request.getRequestURI()) ? DdcTenantIngressProperties.ROUTE_READ_SCOPE
                            : DdcTenantIngressProperties.ROUTE_REPORT_SCOPE;
                    var caller = properties.authorizedPublisher(token, scope);
                    caller.ifPresent(clientId -> request.setAttribute(DdcTenantIngressRoutePublicationController.CALLER, clientId));
                    return new AuthorizationDecision(caller.isPresent());
                }));
        http.addFilterBefore(bearer, AnonymousAuthenticationFilter.class);
        http.addFilterBefore(observations, IdpBearerAuthenticationFilter.class);
        return http.build();
    }

    private static HttpSecurity stateless(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable).cors(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .securityContext(context -> context.requireExplicitSave(true).securityContextRepository(new NullSecurityContextRepository()))
                .requestCache(cache -> cache.requestCache(new NullRequestCache()));
    }
}
