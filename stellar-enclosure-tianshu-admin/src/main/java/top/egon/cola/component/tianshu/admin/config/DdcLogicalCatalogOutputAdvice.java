package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.util.RawValue;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.util.function.SingletonSupplier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import top.egon.cola.component.tianshu.admin.controller.metadata.DdcLogicalCatalogController;
import top.egon.cola.component.tianshu.api.catalog.DdcLogicalCatalogContract;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.jianshen.starter.field.PermissionJsonMapperFactory;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionExecutionGuard;
import top.egon.cola.platform.tianquan.jianshen.starter.permission.PermissionServiceOutputProjection;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Projects only the four compiled logical catalog GET responses before MVC writes their bodies. */
@RestControllerAdvice(assignableTypes = DdcLogicalCatalogController.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "egon.cola.platform.tianquan.jianshen", name = "enabled", havingValue = "true")
public class DdcLogicalCatalogOutputAdvice implements ResponseBodyAdvice<Object> {
    private static final Set<String> CATALOG_PATHS = Set.of(DdcLogicalCatalogContract.BUSINESS_PATH,
            DdcLogicalCatalogContract.BUSINESSES_PATH, DdcLogicalCatalogContract.APPLICATION_PATH,
            DdcLogicalCatalogContract.APPLICATIONS_PATH);

    private final ObjectProvider<PermissionServiceOutputProjection> projection;
    private final PermissionExecutionGuard execution;
    private final SingletonSupplier<ObjectMapper> transport;

    public DdcLogicalCatalogOutputAdvice(ObjectProvider<PermissionServiceOutputProjection> projection,
            PermissionExecutionGuard execution, PermissionJsonMapperFactory fields,
            @Qualifier("jacksonObjectMapper") ObjectProvider<ObjectMapper> mapper) {
        this.projection = projection;
        this.execution = execution;
        this.transport = SingletonSupplier.of(() -> fields.forTransport(mapper.getObject()));
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        var mapping = returnType.getMethodAnnotation(GetMapping.class);
        return returnType.getDeclaringClass() == DdcLogicalCatalogController.class
                && mapping != null && mapping.value().length == 1 && CATALOG_PATHS.contains(mapping.value()[0])
                && returnType.hasMethodAnnotation(PermissionResource.class)
                && MappingJackson2HttpMessageConverter.class.isAssignableFrom(converterType);
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request, ServerHttpResponse response) {
        if (body == null || !HttpMethod.GET.equals(request.getMethod())) {
            return body;
        }
        String apiKey = returnType.getMethodAnnotation(PermissionResource.class).key();
        try {
            byte[] json = projection.getObject().project(apiKey, sink -> {
                try (var ignored = execution.open(apiKey)) {
                    transport.obtain().writeValue(sink, body);
                }
            });
            // All bytes were produced by the compiled Jackson writer and passed the final current-policy fence.
            return new RawValue(new String(json, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException("Logical catalog response could not be serialized", failure);
        }
    }
}
