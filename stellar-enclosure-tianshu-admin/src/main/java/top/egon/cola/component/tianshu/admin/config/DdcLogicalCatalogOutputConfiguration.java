package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.util.RawValue;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authorization.method.AuthorizationInterceptorsOrder;
import org.springframework.util.ClassUtils;
import org.springframework.util.function.SingletonSupplier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import top.egon.cola.component.tianshu.admin.controller.metadata.DdcLogicalCatalogController;
import top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.jianshen.starter.field.PermissionJsonMapperFactory;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionContext;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionServiceOutputProjection;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.UndeclaredThrowableException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "egon.cola.platform.tianquan.jianshen", name = "enabled", havingValue = "true")
public class DdcLogicalCatalogOutputConfiguration {
    private static final Set<String> CATALOG_PATHS = Set.of(DdcLogicalCatalogContract.BUSINESS_PATH,
            DdcLogicalCatalogContract.BUSINESSES_PATH, DdcLogicalCatalogContract.APPLICATION_PATH,
            DdcLogicalCatalogContract.APPLICATIONS_PATH);

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    Advisor ddcLogicalCatalogOutputAdvisor(ObjectProvider<PermissionServiceOutputProjection> projection,
            ObjectProvider<PermissionJsonMapperFactory> fields,
            @Qualifier("jacksonObjectMapper") ObjectProvider<ObjectMapper> mapper) {
        var transport = SingletonSupplier.of(() -> fields.getObject().forTransport(mapper.getObject()));
        var pointcut = new StaticMethodMatcherPointcut() {
            @Override
            public boolean matches(Method method, Class<?> targetClass) {
                var mapping = method.getAnnotation(GetMapping.class);
                return ClassUtils.getUserClass(targetClass) == DdcLogicalCatalogController.class
                        && method.getDeclaringClass() == DdcLogicalCatalogController.class
                        && mapping != null && mapping.value().length == 1 && CATALOG_PATHS.contains(mapping.value()[0])
                        && method.isAnnotationPresent(PermissionResource.class);
            }
        };
        var advisor = new DefaultPointcutAdvisor(pointcut, (MethodInterceptor) invocation -> {
            if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes servlet)
                    || !HttpMethod.GET.matches(servlet.getRequest().getMethod())) {
                return invocation.proceed();
            }
            var apiKey = invocation.getMethod().getAnnotation(PermissionResource.class).key();
            if (!apiKey.equals(PermissionExecutionContext.currentApiKeyOrNull())) {
                throw new org.springframework.security.authorization.AuthorizationDeniedException("FIELD_API_BOUNDARY_REQUIRED");
            }
            return project(invocation, apiKey, projection.getObject(), transport);
        });
        // Start the synchronized output boundary before the compiled method authorization advisor.
        advisor.setOrder(AuthorizationInterceptorsOrder.PRE_AUTHORIZE.getOrder() - 1);
        return advisor;
    }

    private static ResponseEntity<?> project(MethodInvocation invocation, String apiKey,
            PermissionServiceOutputProjection projection, SingletonSupplier<ObjectMapper> transport) throws Exception {
        var response = new AtomicReference<ResponseEntity<?>>();
        try {
            byte[] json = projection.project(apiKey, sink -> {
                var entity = invokeCatalogMethod(invocation);
                response.set(entity);
                if (entity.getBody() == null) throw new EmptyCatalogResponse();
                try {
                    transport.obtain().writeValue(sink, entity.getBody());
                } catch (IOException failure) {
                    throw new UncheckedIOException("Logical catalog response could not be serialized", failure);
                }
            });
            var entity = response.get();
            return ResponseEntity.status(entity.getStatusCode()).headers(entity.getHeaders())
                    .body(new RawValue(new String(json, StandardCharsets.UTF_8)));
        } catch (EmptyCatalogResponse empty) {
            return response.get();
        }
    }

    private static ResponseEntity<?> invokeCatalogMethod(MethodInvocation invocation) throws Exception {
        try {
            return (ResponseEntity<?>) invocation.proceed();
        } catch (Exception | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new UndeclaredThrowableException(failure);
        }
    }

    /** Preserves a bodyless lookup miss after the normal method authorization. */
    private static final class EmptyCatalogResponse extends RuntimeException {
        private EmptyCatalogResponse() {
            super(null, null, false, false);
        }
    }
}
