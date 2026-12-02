package top.egon.cola.component.tianshu.admin.controller.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ReportCommand;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ReportResult;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ResolveResult;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressRoutePublicationService;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceAccess;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.LocalizedText;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionMessage;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;

import java.io.IOException;
import java.util.Set;

@Slf4j
@RestController("ddcTenantIngressRoutePublicationController")
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@PermissionMessage(pageCode = "tianshu.permissions", key = "api.tenantIngress.routeRead", defaultLocale = "en-US",
        defaults = @LocalizedText(locale = "en-US", text = "Read the accepted tenant ingress route publication"))
@PermissionMessage(pageCode = "tianshu.permissions", key = "api.tenantIngress.routeReport", defaultLocale = "en-US",
        defaults = @LocalizedText(locale = "en-US", text = "Submit tenant ingress route publication evidence"))
public class DdcTenantIngressRoutePublicationController {
    public static final String RESOLVE = "/internal/v1/tenant-ingress/route-publications:resolve";
    public static final String REPORT = "/internal/v1/tenant-ingress/route-publications:report";
    public static final String CALLER = "top.egon.cola.component.tianshu.admin.tenantIngress.verifiedPublisher";

    private static final int MAX_REPORT_BYTES = 32 * 1024 * 1024;
    private static final Set<String> STRINGS = Set.of("reportId", "changeId", "revision", "fence", "digest", "host", "action",
            "code", "outcome", "reasonCode", "name", "uid", "resourceVersion", "service", "serviceUid", "endpointSetDigest",
            "nonce", "instanceId", "receiver", "kind", "app", "proofDigest", "observedAt");

    @Qualifier("jacksonObjectMapper") private final ObjectMapper mapper;
    private final ValidationUtils validation;
    @Qualifier("ddcTenantIngressRoutePublicationService") private final DdcTenantIngressRoutePublicationService authority;

    @PostMapping(RESOLVE)
    @PermissionResource(key = "tianshu.api.tenantIngress.routeRead", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.tenantIngress.routeRead", access = ResourceAccess.INTERNAL,
            allowedPrincipals = PermissionManifest.PrincipalType.SERVICE, oauthScopes = DdcTenantIngressProperties.ROUTE_READ_SCOPE)
    public ResponseEntity<ResolveResult> resolve(HttpServletRequest request, @RequestAttribute(CALLER) String publisher) {
        if (!body(request, 16).isEmpty()) throw malformed();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authority.resolve(publisher));
    }

    @PostMapping(REPORT)
    @PermissionResource(key = "tianshu.api.tenantIngress.routeReport", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.tenantIngress.routeReport", access = ResourceAccess.INTERNAL,
            allowedPrincipals = PermissionManifest.PrincipalType.SERVICE, oauthScopes = DdcTenantIngressProperties.ROUTE_REPORT_SCOPE)
    public ResponseEntity<ReportResult> report(HttpServletRequest request, @RequestAttribute(CALLER) String publisher) {
        ReportCommand report;
        try {
            JsonNode body = body(request, MAX_REPORT_BYTES);
            requireScalars(body, 0);
            report = validation.validate(mapper.readerFor(ReportCommand.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .with(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                    .readValue(body.traverse(mapper)));
        } catch (IOException | IllegalArgumentException | ConstraintViolationException invalid) {
            throw malformed();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authority.report(publisher, report));
    }

    private JsonNode body(HttpServletRequest request, int limit) {
        try {
            if (request.getQueryString() != null || request.getContentLengthLong() > limit || request.getContentType() == null
                    || !MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(request.getContentType()))) throw malformed();
            byte[] input = request.getInputStream().readNBytes(limit + 1);
            if (input.length > limit) throw malformed();
            JsonNode body = mapper.reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(input);
            if (body == null || !body.isObject()) throw malformed();
            return body;
        } catch (IOException | IllegalArgumentException invalid) {
            throw malformed();
        }
    }

    private static void requireScalars(JsonNode node, int depth) {
        if (depth > 12) throw malformed();
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                String name = entry.getKey();
                JsonNode value = entry.getValue();
                if (STRINGS.contains(name) && !value.isNull() && !value.isTextual()
                        || "observedAt".equals(name) && (!value.isTextual() || !value.textValue().endsWith("Z"))
                        || "present".equals(name) && !value.isBoolean()
                        || Set.of("attempt", "generation", "observedGeneration", "remainingMillis", "statusCode").contains(name)
                                && !value.isNull() && !value.isIntegralNumber()
                        || "readyInstanceIds".equals(name) && (!value.isArray()
                                || value.valueStream().anyMatch(item -> !item.isTextual()))) throw malformed();
                requireScalars(value, depth + 1);
            });
        } else if (node.isArray()) {
            node.forEach(item -> requireScalars(item, depth + 1));
        }
    }

    private static DdcTenantIngressException malformed() {
        return new DdcTenantIngressException(400, "TENANT_INGRESS_ROUTE_REPORT_MALFORMED");
    }
}
