package top.egon.cola.component.tianshu.admin.security.ingress;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;

@Validated
@ConfigurationProperties("egon.cola.component.tianshu.tenant-ingress")
public record DdcTenantIngressControlProperties(
        @NotNull @Positive @DefaultValue(DdcTenantIngressProperties.CONTROL_OWNER) Long controlOwnerIdentityTenantId) {
}
