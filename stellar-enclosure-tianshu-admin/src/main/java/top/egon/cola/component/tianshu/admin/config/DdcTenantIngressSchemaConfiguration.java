package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Slf4j
@Configuration(value = "ddcTenantIngressSchemaConfiguration", proxyBeanMethods = false)
public class DdcTenantIngressSchemaConfiguration {
    private static final String SCHEMA_RESOURCE = "tenant-ingress/tenant-ingress.schema.json";
    private static final String SCHEMA_DIGEST = "0c4e12a8c4a44d361c961001b8829649fffcbd38091b8661dc09300868582fbd";
    private static final int SCHEMA_RESOURCE_LIMIT = 16 * 1024;

    // Intake is available when the HTTP Shoubing starter is disabled, without another default codec candidate.
    @Bean(value = "ddcTenantIngressInputMaterialCodec", defaultCandidate = false)
    TenantIngressMaterialCodec ddcTenantIngressInputMaterialCodec(@Qualifier("jacksonObjectMapper") ObjectMapper mapper) {
        return new TenantIngressMaterialCodec(mapper);
    }

    @Bean("ddcTenantIngressDraft07Schema")
    public Schema ddcTenantIngressDraft07Schema(@Qualifier("jacksonObjectMapper") ObjectMapper mapper) {
        try (var in = new ClassPathResource(SCHEMA_RESOURCE).getInputStream()) {
            byte[] bytes = in.readNBytes(SCHEMA_RESOURCE_LIMIT + 1);
            if (bytes.length > SCHEMA_RESOURCE_LIMIT || !SCHEMA_DIGEST.equals(digest(bytes))) {
                log.warn("Tenant ingress schema failed its fixed resource checksum");
                throw unavailable();
            }
            var registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7, builder -> builder
                    .schemaLoader(loader -> loader.fetchRemoteResources(false).allow(ignored -> false))
                    .schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(false).failFast(true).build()));
            var schema = registry.getSchema(mapper.readTree(bytes));
            schema.initializeValidators();
            return schema;
        } catch (DdcTenantIngressException failure) {
            throw failure;
        } catch (IOException | NoSuchAlgorithmException | RuntimeException failure) {
            log.warn("Tenant ingress schema unavailable ({})", failure.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private static String digest(byte[] bytes) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static DdcTenantIngressException unavailable() {
        return new DdcTenantIngressException(503, "TENANT_INGRESS_SCHEMA_UNAVAILABLE");
    }
}
