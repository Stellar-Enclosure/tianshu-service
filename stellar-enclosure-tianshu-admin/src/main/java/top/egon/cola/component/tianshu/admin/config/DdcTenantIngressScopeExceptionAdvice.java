package top.egon.cola.component.tianshu.admin.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import top.egon.cola.component.common.core.pojo.ResultRecord;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.platform.tianquan.shoubing.starter.security.IdpSecurityObservationFilter;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(name = "ddcTenantIngressScopeExceptionAdvice")
public class DdcTenantIngressScopeExceptionAdvice {

    @ExceptionHandler(DdcTenantIngressAccessPolicy.Forbidden.class)
    public ResponseEntity<ResultRecord<Void>> forbidden(
            DdcTenantIngressAccessPolicy.Forbidden failure, HttpServletRequest request) {
        if (!IdpSecurityObservationFilter.beforeAuthorizationDenied(request)) {
            log.debug("Tenant ingress scope denial audit is unavailable");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                    .body(ResultRecord.failure(503, "OAUTH_AUDIT_DELIVERY_UNAVAILABLE", "OAUTH_AUDIT_DELIVERY_UNAVAILABLE"));
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN).cacheControl(CacheControl.noStore())
                .body(ResultRecord.failure(56470, DdcTenantIngressAccessPolicy.FORBIDDEN_CODE,
                        "Tenant ingress control scope is unavailable"));
    }
}
