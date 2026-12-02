package top.egon.cola.component.tianshu.admin.controller.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties.CallerBindingDTO;
import top.egon.cola.component.tianshu.admin.security.management.DdcAdminAuthenticationEntryPoint;
import top.egon.cola.component.tianshu.admin.service.config.DdcTenantIngressLeaseService;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceAccess;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.LocalizedText;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionMessage;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressErrorEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressErrorWriter;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseRequestDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpSecurityObservationFilter;

import java.io.IOException;

@Slf4j
@RestController("ddcTenantIngressLeaseController")
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@PermissionMessage(pageCode = "tianshu.permissions", key = "api.tenantIngress.snapshotLeases", defaultLocale = "en-US",
        defaults = @LocalizedText(locale = "en-US", text = "Resolve tenant ingress snapshot leases for an authorized service"))
public class DdcTenantIngressLeaseController {
    public static final String PATH = "/internal/v1/tenant-ingress/snapshot-leases:resolve";
    public static final String CALLER = "top.egon.cola.component.tianshu.admin.tenantIngress.verifiedCaller";
    private static final int MAX_BODY_BYTES = 256 * 1024;

    @Qualifier("jacksonObjectMapper") private final ObjectMapper mapper;
    private final ValidationUtils validation;
    @Qualifier("ddcTenantIngressLeaseService") private final DdcTenantIngressLeaseService authority;
    private final TenantIngressErrorWriter errors;
    @Qualifier("ddcAdminAuthenticationEntryPoint") private final DdcAdminAuthenticationEntryPoint securityErrors;

    @PostMapping(PATH)
    @PermissionResource(key = "tianshu.api.tenantIngress.snapshotLeases", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.tenantIngress.snapshotLeases", access = ResourceAccess.INTERNAL,
            allowedPrincipals = PermissionManifest.PrincipalType.SERVICE, oauthScopes = DdcTenantIngressProperties.SNAPSHOT_SCOPE)
    public void resolve(HttpServletRequest request, HttpServletResponse response,
                        @RequestAttribute(CALLER) CallerBindingDTO caller) throws IOException {
        TenantIngressSnapshotLeaseRequestDTO command;
        try {
            command = readCommand(request);
        } catch (IllegalArgumentException | JsonProcessingException | ConstraintViolationException invalid) {
            errors.write(request, response, TenantIngressErrorEnum.MALFORMED);
            return;
        }
        try {
            var result = authority.resolve(command, caller.apps());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            mapper.writeValue(response.getOutputStream(), result);
        } catch (DdcTenantIngressLeaseService.Rejected failure) {
            if (failure.reason() == DdcTenantIngressLeaseService.ReasonEnum.SCOPE_DENIED
                    && !IdpSecurityObservationFilter.beforeAuthorizationDenied(request)) {
                // The observation filter retains the result for this request so the established handler reuses it.
                securityErrors.handle(request, response, new AccessDeniedException("Tenant ingress lease scope denied"));
                return;
            }
            var error = switch (failure.reason()) {
                case INVALID_REQUEST -> TenantIngressErrorEnum.MALFORMED;
                case SCOPE_DENIED -> TenantIngressErrorEnum.IDENTITY_MISMATCH;
                case UNAVAILABLE -> TenantIngressErrorEnum.SNAPSHOT_UNAVAILABLE;
            };
            errors.write(request, response, error);
        }
    }

    private TenantIngressSnapshotLeaseRequestDTO readCommand(HttpServletRequest request) throws IOException {
        if (request.getQueryString() != null || request.getContentLengthLong() > MAX_BODY_BYTES
                || request.getContentType() == null
                || !MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(request.getContentType()))) {
            throw new IllegalArgumentException("Invalid tenant ingress lease request");
        }
        byte[] bytes = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) throw new IllegalArgumentException("Invalid tenant ingress lease request");
        JsonNode body = mapper.readerFor(JsonNode.class)
                .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readValue(bytes);
        if (body == null || !body.path("instanceId").isTextual() || !body.path("known").isArray()) {
            throw new IllegalArgumentException("Invalid tenant ingress lease request");
        }
        for (JsonNode known : body.path("known")) {
            if (!known.path("host").isTextual() || !known.path("revision").isTextual()
                    || !known.path("digest").isTextual() || !known.path("fence").isTextual()) {
                throw new IllegalArgumentException("Invalid tenant ingress lease request");
            }
        }
        TenantIngressSnapshotLeaseRequestDTO command = mapper.readerFor(TenantIngressSnapshotLeaseRequestDTO.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(body.traverse(mapper));
        return validation.validate(command);
    }
}
