package top.egon.cola.component.tianshu.admin.controller.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceAccess;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.LocalizedText;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionMessage;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressErrorEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressErrorWriter;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressRequestContextVO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressRouteKindEnum;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@RestController("ddcTenantIngressConfigController")
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@PermissionMessage(pageCode = "tianshu.permissions", key = "api.tenantIngress.config", defaultLocale = "en-US",
        defaults = @LocalizedText(locale = "en-US", text = "Read the public configuration script on the verified tenant ingress"))
public class DdcTenantIngressConfigController {
    private final TenantIngressErrorWriter errors;

    @RequestMapping(path = "/internal/public/tenant-ingress/config/{app}.js",
            method = {RequestMethod.GET, RequestMethod.HEAD})
    @PermissionResource(key = "tianshu.api.tenantIngress.config", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.tenantIngress.config", access = ResourceAccess.PUBLIC)
    public void config(HttpServletRequest request, HttpServletResponse response) throws IOException {
        var pinned = TenantIngressRequestContextVO.find(request).orElse(null);
        if (pinned == null || pinned.routeKind() != TenantIngressRouteKindEnum.PUBLIC_CONFIG) {
            errors.write(request, response, TenantIngressErrorEnum.UNTRUSTED);
            return;
        }
        if (request.getContentLengthLong() > 0 || request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
            errors.write(request, response, TenantIngressErrorEnum.MALFORMED);
            return;
        }
        String json = pinned.snapshot().configJson(pinned.appCode());
        if (json == null) {
            errors.write(request, response, TenantIngressErrorEnum.SNAPSHOT_UNAVAILABLE);
            return;
        }
        response.setContentType("application/javascript; charset=utf-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader(HttpHeaders.VARY, HttpHeaders.HOST);
        response.setHeader("X-Stellar-Entry-Revision", pinned.revision());
        response.setHeader("X-Stellar-Entry-Digest", pinned.digest());
        if (!"HEAD".equals(request.getMethod())) {
            String script = "window.__STELLAR_CONFIG__ = Object.freeze(" + json + ");";
            response.getOutputStream().write(script.getBytes(StandardCharsets.UTF_8));
        }
    }
}
