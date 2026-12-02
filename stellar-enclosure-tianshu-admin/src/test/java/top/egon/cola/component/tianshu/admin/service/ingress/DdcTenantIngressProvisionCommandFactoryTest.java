package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressSchemaConfiguration;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.ProvisioningBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO.TenantBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressIntentBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DdcTenantIngressProvisionCommandFactoryTest {
    static final String CODE = "newco";
    static final String SUFFIX = "stellar.k8s.internal.egon.top";
    static final String HOST = CODE + "." + SUFFIX;
    static final String DIGEST = "a".repeat(64);
    static final String ADMIN = "existing-admin";
    static final String ADOPT_ID = "127000001";
    private final DdcTenantIngressProvisionCommandFactory commands = new DdcTenantIngressProvisionCommandFactory(new ObjectMapper());

    @Test
    void newRevisionRetainsTheExactOriginalDefinitionForOwnerReplay() {
        var original = tenant("Initial display", true, "create", List.of("yuheng", "portal"));
        var current = tenant("Changed display", true, "create", List.of("portal", "tianshu"));
        var first = commands.current(document(original), original, "101", 1L, null);
        var next = commands.current(document(current), current, "102", 2L, "101");
        var frozen = commands.canonical(first);
        var archived = commands.origin(intent(original, frozen, commands.digest(first)));
        assertThat(archived).isEqualTo(first).isNotEqualTo(next);
        assertThat(archived.name()).isEqualTo("Initial display");
        assertThat(archived.requestDigest()).isEqualTo(DIGEST).isNotEqualTo(commands.digest(first));
        assertThat(first.applications()).containsExactly("portal", "yuheng");
        assertThat(first.identityTenantId()).isNull();
        assertThat(commands.canonical(archived)).isEqualTo(frozen);
    }

    @Test
    void adoptedIdentityAndOriginDigestStayExact() {
        var tenant = tenant("Adopted display", true, "adopt", List.of("portal"));
        var command = commands.current(document(tenant), tenant, "101", 1L, null);
        assertThat(command.identityTenantId()).isEqualTo(ADOPT_ID);
        assertThat(command.initialAdminSubject()).isNull();
        var frozen = commands.canonical(command);
        assertThat(commands.origin(intent(tenant, frozen, commands.digest(command)))).isEqualTo(command);
        assertThatThrownBy(() -> commands.origin(intent(tenant, frozen, DIGEST)))
                .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> assertThat(failure.status()).isEqualTo(503));
        assertThatThrownBy(() -> commands.origin(intent(tenant,
                frozen.replace("\"changeId\":", "\"changeId\":\"101\",\"changeId\":"), commands.digest(command))))
                .isInstanceOf(DdcTenantIngressException.class);
    }

    @Test
    void rejectsCurrentValuesOutsideTheIdentityOwnerContractBeforeNetworkAccess() {
        var unsupported = new TenantBO(CODE, "Tenant", HOST, true,
                new ProvisioningBO("create", "a".repeat(65), null), List.of("portal"));
        assertThatThrownBy(() -> commands.current(document(unsupported), unsupported, "101", 1L, null))
                .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> {
                    assertThat(failure.status()).isEqualTo(400);
                    assertThat(failure.code()).isEqualTo("TENANT_INGRESS_OWNER_COMMAND_INVALID");
                });
    }

    @Test
    void carriesMaximumUnicodeSchemaNameIntoTheImmutableOwnerCommand() {
        var mapper = new ObjectMapper();
        var schema = new DdcTenantIngressSchemaConfiguration()
                .ddcTenantIngressDraft07Schema(mapper);
        var parser = new DdcTenantIngressDocumentValidator(schema,
                new TenantIngressMaterialCodec(mapper));
        var name = "😀".repeat(128);
        var document = parser.parse("""
                tenantIngress:
                  schemaVersion: 1
                  environment: test
                  domainSuffix: stellar.k8s.internal.egon.top
                  tenants:
                    - code: newco
                      name: '%s'
                      hostname: newco.stellar.k8s.internal.egon.top
                      enabled: true
                      provisioning:
                        mode: create
                        initialAdminSubject: existing-admin
                      applications: [portal]
                """.formatted(name));
        var tenant = document.tenants().getFirst();
        assertThat(tenant.name()).isEqualTo(name).hasSize(256);
        var command = commands.current(document, tenant, "101", 1L, null);
        assertThat(command.name()).isEqualTo(name);
        var frozen = commands.canonical(command);
        var archived = commands.origin(intent(tenant, frozen, commands.digest(command)));
        assertThat(archived).isEqualTo(command);
        assertThat(commands.canonical(archived)).isEqualTo(frozen);
    }

    @Test
    void limitsDirectOwnerCommandToTwoHundredCodePoints() {
        var ceiling = tenant("😀".repeat(200), true, "create", List.of("portal"));
        assertThat(commands.current(document(ceiling), ceiling, "101", 1L, null).name()).isEqualTo(ceiling.name());
        var overflow = tenant("😀".repeat(201), true, "create", List.of("portal"));
        assertThatThrownBy(() -> commands.current(document(overflow), overflow, "101", 1L, null))
                .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> {
                    assertThat(failure.status()).isEqualTo(400);
                    assertThat(failure.code()).isEqualTo("TENANT_INGRESS_OWNER_COMMAND_INVALID");
                });
    }

    static TenantBO tenant(String name, boolean enabled, String mode, List<String> applications) {
        var provisioning = new ProvisioningBO(mode, "create".equals(mode) ? ADMIN : null, "adopt".equals(mode) ? ADOPT_ID : null);
        return new TenantBO(CODE, name, HOST, enabled, provisioning, applications);
    }

    static DdcTenantIngressDocumentBO document(TenantBO tenant) {
        return new DdcTenantIngressDocumentBO("test", SUFFIX, List.of(tenant), "{}", DIGEST);
    }

    private static DdcTenantIngressIntentBO intent(TenantBO tenant, String frozen, String digest) {
        var provisioning = tenant.provisioning();
        return new DdcTenantIngressIntentBO(1L, "test", CODE, HOST, "auth-" + HOST, provisioning.mode(),
                provisioning.identityTenantId() == null ? null : Long.valueOf(provisioning.identityTenantId()),
                provisioning.initialAdminSubject(), null, "101", 1L, digest, frozen, 1L, false, 0L);
    }
}
