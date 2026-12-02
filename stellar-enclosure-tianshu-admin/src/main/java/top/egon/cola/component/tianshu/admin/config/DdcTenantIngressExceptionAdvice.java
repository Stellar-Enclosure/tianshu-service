package top.egon.cola.component.tianshu.admin.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import top.egon.cola.component.common.core.pojo.ResultRecord;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(name = "ddcTenantIngressExceptionAdvice")
public class DdcTenantIngressExceptionAdvice {
    @ExceptionHandler(DdcTenantIngressException.class)
    public ResponseEntity<ResultRecord<Void>> handle(DdcTenantIngressException failure) {
        if (failure.status() == 503) {
            log.debug("Tenant ingress service unavailable ({})", failure.code());
        }
        return ResponseEntity.status(failure.status()).cacheControl(CacheControl.noStore())
                .body(ResultRecord.failure(failure.status(), failure.code(), "Tenant ingress request rejected"));
    }
}
