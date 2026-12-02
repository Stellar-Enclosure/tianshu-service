package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import top.egon.cola.component.tianshu.admin.dao.DdcTenantIngressManagementMapper;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressDesiredConverter;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressDesiredConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressIntentConverter;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressIntentConverterImpl;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressStepConverter;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcTenantIngressStepConverterImpl;
import top.egon.cola.component.tianshu.admin.repository.impl.DdcTenantIngressManagementRepositoryImpl;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressControlProperties;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressAcceptedMaterialReader;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressDocumentValidator;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisioningService;
import top.egon.cola.component.tianshu.admin.service.notification.DdcTenantIngressDeliveryHandler;
import top.egon.cola.platform.tianquan.shoubing.starter.autoconfigure.IdpStarterAutoConfiguration;
import top.egon.cola.platform.tianquan.shoubing.starter.autoconfigure.IdpStarterProperties;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceOAuth2Client;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpTransportBindingProperties;
import top.egon.cola.platform.tianquan.shoubing.starter.client.ProjectedClientRegistrationRepository;
import top.egon.cola.platform.tianquan.shoubing.starter.state.IdentityAuthorityProperties;

import java.time.Clock;
import java.util.LinkedHashSet;

/** The lite publisher imports this configuration explicitly for tenant ingress deliveries. */
@Slf4j
@ConditionalOnProperty(name = DdcTenantIngressProvisioningProperties.PREFIX + ".enabled", havingValue = "true")
@EnableConfigurationProperties(DdcTenantIngressControlProperties.class)
@Import({DdcTenantIngressProvisioningConfiguration.class, DdcTenantIngressSchemaConfiguration.class,
        DdcTenantIngressDocumentValidator.class, DdcTenantIngressManagementRepositoryImpl.class,
        DdcTenantIngressAcceptedMaterialReader.class, DdcTenantIngressProvisioningService.class,
        DdcTenantIngressDeliveryHandler.class})
public class DdcTenantIngressWorkerConfiguration {
    private static final String IDP_PREFIX = "egon.cola.platform.tianquan.shoubing";

    @Bean("ddcTenantIngressManagementMapper")
    DdcTenantIngressManagementMapper ingressMapper(@Qualifier("sqlSessionTemplate") SqlSessionTemplate sessions) {
        return sessions.getMapper(DdcTenantIngressManagementMapper.class);
    }

    @Bean("ddcTenantIngressIntentConverterImpl")
    DdcTenantIngressIntentConverter intentConverter() {
        return new DdcTenantIngressIntentConverterImpl();
    }

    @Bean("ddcTenantIngressDesiredConverterImpl")
    DdcTenantIngressDesiredConverter desiredConverter() {
        return new DdcTenantIngressDesiredConverterImpl();
    }

    @Bean("ddcTenantIngressStepConverterImpl")
    DdcTenantIngressStepConverter stepConverter() {
        return new DdcTenantIngressStepConverterImpl();
    }

    @Bean(name = "idpServiceOAuth2Client", destroyMethod = "close")
    IdpServiceOAuth2Client serviceOAuth(Environment environment,
            @Qualifier("jacksonObjectMapper") ObjectMapper mapper,
            @Qualifier("ddcPublishClock") Clock clock,
            DdcTenantIngressProvisioningProperties provisioning) {
        var binder = Binder.get(environment);
        var properties = binder.bind(IDP_PREFIX, Bindable.of(IdpStarterProperties.class))
                .orElseThrow(DdcTenantIngressWorkerConfiguration::projectionRequired);
        var projection = binder.bind(IDP_PREFIX + ".projection", Bindable.of(IdpStarterProperties.ProjectedIdentityProperties.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
                .orElseThrow(DdcTenantIngressWorkerConfiguration::projectionRequired);
        if (!properties.isEnabled() || projection.getServiceCredentialsFile() == null) throw projectionRequired();
        var service = properties.getServiceClient();
        service.validate(true);
        var registrations = new ProjectedClientRegistrationRepository(projection.getServiceCredentialsFile(),
                mapper, service.getCredentialVersions());
        var required = new LinkedHashSet<>(service.getTenantRegistrationIds().values());
        required.add(service.getRegistrationId());
        required.add(provisioning.identityEndpoint().registrationId());
        required.add(provisioning.authorizationEndpoint().registrationId());
        registrations.verifyAvailable(required);

        var transport = binder.bind(IDP_PREFIX + ".transport", Bindable.of(IdpTransportBindingProperties.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT)).orElseGet(IdpTransportBindingProperties::new);
        var authority = binder.bind(IDP_PREFIX + ".authority", Bindable.of(IdentityAuthorityProperties.class))
                .orElseGet(IdentityAuthorityProperties::new);
        var starter = new IdpStarterAutoConfiguration();
        var converter = starter.idpClientCredentialsRequestEntityConverter(
                starter.idpTransportBindingRegistry(transport, starter.idpTransportBindingConverter()));
        var authorized = new InMemoryOAuth2AuthorizedClientService(registrations);
        var manager = starter.idpOAuth2AuthorizedClientManager(registrations, authorized, converter, properties, authority);
        var oauth = IdpServiceOAuth2Client.createConfigured(manager, converter, clock, service.getRenewalSkew(),
                registrations, authorized, starter.trustedIssuerRegistry(properties), properties);
        try {
            requireOwnerRegistration(oauth, provisioning.identityEndpoint(), DdcTenantIngressProvisioningProperties.IDENTITY_SCOPE);
            requireOwnerRegistration(oauth, provisioning.authorizationEndpoint(), DdcTenantIngressProvisioningProperties.AUTHORIZATION_SCOPE);
        } catch (RuntimeException failure) {
            oauth.close();
            throw failure;
        }
        log.info("Projected SERVICE registrations validated for the tenant ingress publisher");
        return oauth;
    }

    private static void requireOwnerRegistration(IdpServiceOAuth2Client oauth,
            DdcTenantIngressProvisioningProperties.EndpointBO endpoint, String scope) {
        var key = oauth.authorizationKey(endpoint.tokenRequest(scope));
        if (!endpoint.issuer().toASCIIString().equals(key.issuer())) {
            throw new IllegalStateException("TIANSHU_TENANT_INGRESS_WORKER_SERVICE_ISSUER_MISMATCH");
        }
    }

    private static IllegalStateException projectionRequired() {
        return new IllegalStateException("TIANSHU_TENANT_INGRESS_WORKER_SERVICE_PROJECTION_REQUIRED");
    }
}
