package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressMaterialFactory;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressOwnerReceiptCodec;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisionCommandFactory;
import top.egon.cola.component.tianshu.admin.service.ingress.HttpDdcTenantIngressProvisioningClient;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceOAuth2Client;

@Configuration(value = "ddcTenantIngressProvisioningConfiguration", proxyBeanMethods = false)
@EnableConfigurationProperties(DdcTenantIngressProvisioningProperties.class)
public class DdcTenantIngressProvisioningConfiguration {
    @Bean("ddcTenantIngressProvisionCommandFactory")
    DdcTenantIngressProvisionCommandFactory commands(@Qualifier("jacksonObjectMapper") ObjectMapper mapper) {
        return new DdcTenantIngressProvisionCommandFactory(mapper);
    }

    @Bean("ddcTenantIngressOwnerReceiptCodec")
    @ConditionalOnProperty(prefix = DdcTenantIngressProvisioningProperties.PREFIX, name = "enabled", havingValue = "true")
    DdcTenantIngressOwnerReceiptCodec receipts(@Qualifier("jacksonObjectMapper") ObjectMapper mapper) {
        return new DdcTenantIngressOwnerReceiptCodec(mapper);
    }

    @Bean(value = "ddcTenantIngressProvisioningClient", destroyMethod = "close")
    @ConditionalOnProperty(prefix = DdcTenantIngressProvisioningProperties.PREFIX, name = "enabled", havingValue = "true")
    HttpDdcTenantIngressProvisioningClient client(DdcTenantIngressProvisioningProperties properties,
            @Qualifier("idpServiceOAuth2Client") IdpServiceOAuth2Client oauth,
            @Qualifier("ddcTenantIngressProvisionCommandFactory") DdcTenantIngressProvisionCommandFactory commands,
            @Qualifier("ddcTenantIngressOwnerReceiptCodec") DdcTenantIngressOwnerReceiptCodec receipts,
            @Qualifier("jacksonObjectMapper") ObjectMapper mapper) {
        return new HttpDdcTenantIngressProvisioningClient(properties, oauth, commands, receipts, mapper);
    }

    @Bean("ddcTenantIngressMaterialFactory")
    @ConditionalOnProperty(prefix = DdcTenantIngressProvisioningProperties.PREFIX, name = "enabled", havingValue = "true")
    DdcTenantIngressMaterialFactory materials(DdcTenantIngressProvisioningProperties properties,
            @Qualifier("jacksonObjectMapper") ObjectMapper mapper,
            @Qualifier("ddcTenantIngressOwnerReceiptCodec") DdcTenantIngressOwnerReceiptCodec receipts) {
        return new DdcTenantIngressMaterialFactory(properties, mapper, receipts);
    }
}
