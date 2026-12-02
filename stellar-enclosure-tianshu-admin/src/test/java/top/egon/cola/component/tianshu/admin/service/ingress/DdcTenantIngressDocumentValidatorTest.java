package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.networknt.schema.AbsoluteIri;
import com.networknt.schema.InvalidSchemaException;
import com.networknt.schema.Schema;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.Yaml;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressExceptionAdvice;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressSchemaConfiguration;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressDocumentBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DdcTenantIngressDocumentValidatorTest {
    private static final String DOMAIN = "stellar.k8s.internal.egon.top";
    private static final String HEADER = """
            tenantIngress:
              schemaVersion: 1
              environment: test
              domainSuffix: stellar.k8s.internal.egon.top
              tenants:
            """;
    private static final String CREATE = """
                - code: alpha
                  name: Alpha
                  hostname: alpha.stellar.k8s.internal.egon.top
                  enabled: true
                  provisioning:
                    mode: create
                    initialAdminSubject: 'account:admin'
                  applications: [tianshu, portal]
            """;
    private static final String ADOPT = """
                - code: bravo
                  name: Bravo
                  hostname: bravo.stellar.k8s.internal.egon.top
                  enabled: false
                  provisioning:
                    mode: adopt
                    identityTenantId: '9223372036854775807'
                  applications: [portal]
            """;
    private static final String UNKNOWN_ROOT = HEADER + "    []\nforeignAuthority: https://elsewhere.example\n";
    private static final String YAML_INVALID = "TENANT_INGRESS_YAML_INVALID";
    private static final String SCHEMA_INVALID = "TENANT_INGRESS_SCHEMA_INVALID";
    private static final String CONFLICT = "TENANT_INGRESS_BINDING_CONFLICT";
    private static final int MAX_BYTES = 256 * 1024;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TenantIngressMaterialCodec CODEC = new TenantIngressMaterialCodec(MAPPER);
    private static final Schema SCHEMA = new DdcTenantIngressSchemaConfiguration().ddcTenantIngressDraft07Schema(MAPPER);
    private final DdcTenantIngressDocumentValidator parser = new DdcTenantIngressDocumentValidator(SCHEMA, CODEC);

    @Test
    void rejectsUnsupportedTenantIngressDocument() {
        rejects(UNKNOWN_ROOT, 400, SCHEMA_INVALID);
    }

    @Test
    void freezesBothProvisioningArmsAndCanonicalOrder() throws Exception {
        var parsed = parser.parse(HEADER + ADOPT + CREATE);
        assertThat(parsed.environment()).isEqualTo("test");
        assertThat(parsed.domainSuffix()).isEqualTo(DOMAIN);
        assertThat(parsed.tenants()).extracting(DdcTenantIngressDocumentBO.TenantBO::code)
                .containsExactly("alpha", "bravo");
        assertThat(parsed.tenants().getFirst().applications()).containsExactly("portal", "tianshu");
        var create = parsed.tenants().getFirst().provisioning();
        assertThat(create.initialAdminSubject()).isEqualTo("account:admin");
        assertThat(create.identityTenantId()).isNull();
        var adopt = parsed.tenants().getLast().provisioning();
        assertThat(adopt.initialAdminSubject()).isNull();
        assertThat(adopt.identityTenantId()).isEqualTo("9223372036854775807");
        assertThat(parser.parse(HEADER + CREATE.replace("[tianshu, portal]", "[portal, tianshu]") + ADOPT))
                .isEqualTo(parsed);
        var canonical = MAPPER.readTree(parsed.canonicalJson());
        assertThat(canonical.at("/tenantIngress/tenants/1/provisioning/identityTenantId").isTextual()).isTrue();
        assertThat(canonical.at("/tenantIngress/tenants/0/provisioning").has("identityTenantId")).isFalse();
        assertThat(parsed.digest()).isEqualTo(CODEC.digest(canonical));
        assertThat(parser.parse(HEADER.replace("schemaVersion: 1", "schemaVersion: 1.0") + CREATE + ADOPT))
                .isEqualTo(parsed);
        assertThatThrownBy(() -> parsed.tenants().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> parsed.tenants().getFirst().applications().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void appliesDraft07UsedKeywordsToExactScalarTypes() {
        for (String invalid : List.of(
                HEADER.replace("schemaVersion: 1", "schemaVersion: 2") + CREATE,
                HEADER.replace("schemaVersion: 1", "schemaVersion: '1'") + CREATE,
                HEADER.replace("environment: test", "environment: prod") + CREATE,
                HEADER.replace(DOMAIN, "elsewhere.example") + CREATE,
                HEADER.replace("  environment: test\n", "") + CREATE,
                HEADER.replace("  tenants:", "  arbitraryIssuer: https://untrusted.example\n  tenants:") + CREATE,
                HEADER + "    []\n",
                HEADER + CREATE.replace("      name: Alpha\n", ""),
                HEADER + CREATE.replace("name: Alpha", "name: ''"),
                HEADER + CREATE.replace("name: Alpha", "name: 32"),
                HEADER + CREATE.replace("name: Alpha", "name: Alpha\n      clientId: banned"),
                HEADER + CREATE.replace("enabled: true", "enabled: 'true'"),
                HEADER + CREATE.replace("code: alpha", "code: portal"),
                HEADER + CREATE.replace("code: alpha", "code: ka"),
                HEADER + CREATE.replace("code: alpha", "code: a".repeat(1) + "x".repeat(32)),
                HEADER + CREATE.replace("code: alpha", "code: Alpha"),
                HEADER + CREATE.replace("code: alpha", "code: alpha--test"),
                HEADER + CREATE.replace("alpha." + DOMAIN, "wrong." + DOMAIN),
                HEADER + CREATE.replace("alpha." + DOMAIN, "alpha." + DOMAIN + ":443"),
                HEADER + CREATE.replace("[tianshu, portal]", "[tianshu]"),
                HEADER + CREATE.replace("[tianshu, portal]", "[portal, portal]"),
                HEADER + CREATE.replace("[tianshu, portal]", "[]"),
                HEADER + CREATE.replace("[tianshu, portal]", "[portal, tianshu, tianquan-jianshen, yuheng, portal]"),
                HEADER + CREATE.replace("[tianshu, portal]", "[portal, unknown]"),
                HEADER + CREATE.replace("mode: create", "mode: wrong"),
                HEADER + CREATE.replace("'account:admin'", "null"),
                HEADER + CREATE.replace("'account:admin'", "'one two'"),
                HEADER + CREATE.replace("'account:admin'", "'用户'"),
                HEADER + CREATE.replace("'account:admin'", "\"admin\\n\""),
                HEADER + CREATE.replace("        initialAdminSubject: 'account:admin'\n", ""),
                HEADER + CREATE.replace("mode: create", "mode: create\n        identityTenantId: '401'"),
                HEADER + ADOPT.replace("'9223372036854775807'", "9223372036854775807"),
                HEADER + ADOPT.replace("'9223372036854775807'", "null"),
                HEADER + ADOPT.replace("'9223372036854775807'", "'01'"),
                HEADER + ADOPT.replace("'9223372036854775807'", "'9223372036854775808'"),
                HEADER + ADOPT.replace("mode: adopt", "mode: adopt\n        initialAdminSubject: forbidden"))) {
            rejects(invalid, 400, SCHEMA_INVALID);
        }
    }

    @Test
    void acceptsOnlyExactCanonicalHostsAndReportsCollisions() {
        rejects(HEADER + CREATE + CREATE, 409, CONFLICT);
        rejects(HEADER + CREATE + ADOPT.replace("bravo." + DOMAIN, "alpha." + DOMAIN), 409, CONFLICT);
        rejects(HEADER + CREATE + ADOPT.replace("bravo." + DOMAIN, "ALPHA." + DOMAIN + "."), 409, CONFLICT);
        rejects(HEADER + CREATE + ADOPT.replace("bravo." + DOMAIN, "auth-alpha." + DOMAIN), 409, CONFLICT);
        rejects(HEADER + CREATE.replace("alpha", "auth-alpha"), 409, CONFLICT);
        rejects(HEADER + CREATE.replace("alpha." + DOMAIN, "ALPHA." + DOMAIN), 400, SCHEMA_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "---\n---\n", "root: !custom fixture\n", "root: !!binary eA==\n", "root: &anchor []\n",
            "root: &loop [*loop]\n", "one: &v 17\ntwo: *v\n", "a: &a [x]\nb: &b [*a, *a]\nc: [*b, *b]\n",
            "root: 1\nroot: 2\n", "root: {name: first, \"name\": second}\n",
            "root: {<<: {x: 5}}\n", "root: {'<<': {x: 5}}\n",
            "root: {42: no}\n", "root: !!map {value: !!int not-a-number}\n",
            "root: [yes, .inf]\n", "root: [unclosed\n"
    })
    void rejectsDangerousYamlEvenBeforeSchema(String value) {
        rejects(value, 400, YAML_INVALID);
    }

    @Test
    void enforcesSingleDocumentAndDepthWithoutScanningTextAsSyntax() {
        var valid = HEADER + CREATE.replace("name: Alpha", "name: 'literal &x *x << !tag ---'");
        assertThat(parser.parse(valid).tenants().getFirst().name()).isEqualTo("literal &x *x << !tag ---");
        assertThat(parser.parse("---\n" + valid + "...\n")).isEqualTo(parser.parse(valid));
        String rawName = "literal ${TENANT_LABEL}";
        assertThat(parser.parse(HEADER + CREATE.replace("name: Alpha", "name: '" + rawName + "'"))
                .tenants().getFirst().name()).isEqualTo(rawName);
        rejects(valid + "---\n" + valid, 400, YAML_INVALID);
        rejects(valid + "---\n", 400, YAML_INVALID);
        rejects("deep: " + "[".repeat(21) + "value" + "]".repeat(21), 400, YAML_INVALID);
        rejects("deep: " + "[".repeat(19) + "value" + "]".repeat(19), 400, SCHEMA_INVALID);
    }

    @Test
    void enforcesUtf8AndTenantAndUnicodeBounds() {
        String valid = HEADER + CREATE.replace("name: Alpha", "name: '" + "😀".repeat(128) + "'");
        assertThat(parser.parse(valid).tenants().getFirst().name()).hasSize(256);
        rejects(valid.replace("😀".repeat(128), "😀".repeat(129)), 400, SCHEMA_INVALID);
        rejects((HEADER + CREATE).replace("Alpha", Character.toString((char) 0xd800)), 400, YAML_INVALID);
        rejects((HEADER + CREATE).replace("Alpha", "\"\\uD800\""), 400, YAML_INVALID);

        int remaining = MAX_BYTES - valid.getBytes(StandardCharsets.UTF_8).length - 1;
        String padded = valid + "#" + "界".repeat(remaining / 3) + "x".repeat(remaining % 3);
        assertThat(padded.getBytes(StandardCharsets.UTF_8)).hasSize(MAX_BYTES);
        assertThat(parser.parse(padded)).isEqualTo(parser.parse(valid));
        rejects(padded + "x", 400, YAML_INVALID);

        var many = new StringBuilder(HEADER);
        for (int i = 0; i < 100; i++) {
            many.append(CREATE.replace("alpha", "tenant-" + i));
        }
        assertThat(parser.parse(many.toString()).tenants()).hasSize(100);
        rejects(many + CREATE.replace("alpha", "tenant-extra"), 400, SCHEMA_INVALID);
    }

    @Test
    void compiledResourceMatchesFrozenDigestAndCannotLoadOtherUris() throws Exception {
        try (var input = new ClassPathResource("tenant-ingress/tenant-ingress.schema.json").getInputStream()) {
            assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.readAllBytes())))
                    .isEqualTo("0c4e12a8c4a44d361c961001b8829649fffcbd38091b8661dc09300868582fbd");
        }
        assertThat(SCHEMA.getSchemaContext().getDialect().getId())
                .isEqualTo(SpecificationVersion.DRAFT_7.getDialectId());
        var loader = SCHEMA.getSchemaContext().getSchemaRegistry().getSchemaLoader();
        for (String uri : List.of("https://127.0.0.1:1/schema.json", "file:/private/not-readable",
                "classpath:/other/schema.json")) {
            assertThatThrownBy(() -> loader.getSchemaResource(AbsoluteIri.of(uri)))
                    .isInstanceOf(InvalidSchemaException.class).hasMessageContaining("is not allowed");
        }
    }

    @Test
    void namedIntakeBeansStartWithAndWithoutTheOptionalShoubingCodec() {
        for (boolean sharedCodec : List.of(false, true)) {
            try (var context = new AnnotationConfigApplicationContext()) {
                context.registerBean("jacksonObjectMapper", ObjectMapper.class, () -> MAPPER);
                if (sharedCodec) {
                    context.registerBean("tenantIngressMaterialCodec", TenantIngressMaterialCodec.class, () -> CODEC);
                }
                context.register(DdcTenantIngressDocumentValidator.class, DdcTenantIngressSchemaConfiguration.class);
                context.refresh();
                assertThat(context.getBean("ddcTenantIngressDocumentValidator", DdcTenantIngressDocumentValidator.class)
                        .parse(HEADER + CREATE).tenants()).hasSize(1);
                if (sharedCodec) assertThat(context.getBean(TenantIngressMaterialCodec.class)).isSameAs(CODEC);
            }
        }
    }

    @Test
    void linksTheApprovedEngineAgainstActualJacksonAndYamlClasspath() throws Exception {
        assertThat(MAPPER.version().toString()).isEqualTo("2.21.7");
        assertThat(new YAMLFactory().version().toString()).isEqualTo("2.21.7");
        assertArtifact(Yaml.class, "snakeyaml-2.6.jar");
        assertArtifact(Schema.class, "json-schema-validator-2.0.5.jar");
        assertArtifact(Class.forName("com.ethlo.time.ITU"), "itu-1.14.0.jar");
        assertThat(parser.parse(HEADER + CREATE).tenants()).hasSize(1);
    }

    @Test
    void errorsRemainScopedAndSafeForTheExistingJsonEnvelope() {
        var invalidEngine = mock(Schema.class);
        when(invalidEngine.validate(any(com.fasterxml.jackson.databind.JsonNode.class)))
                .thenThrow(new IllegalStateException("Unsafe transport details"));
        var unusable = new DdcTenantIngressDocumentValidator(invalidEngine, CODEC);
        assertThatThrownBy(() -> unusable.parse(HEADER + CREATE))
                .isInstanceOfSatisfying(DdcTenantIngressException.class, failure ->
                        assertThat(failure.code()).isEqualTo("TENANT_INGRESS_SCHEMA_UNAVAILABLE"));

        var advice = new DdcTenantIngressExceptionAdvice();
        for (int status : List.of(400, 409, 503)) {
            var response = advice.handle(new DdcTenantIngressException(status, YAML_INVALID));
            assertThat(response.getStatusCode().value()).isEqualTo(status);
            assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
            assertThat(response.getBody().status()).isEqualTo(YAML_INVALID);
            assertThat(response.getBody().success()).isFalse();
            assertThat(response.getBody().data()).isNull();
        }
    }

    private void rejects(String input, int status, String code) {
        assertThatThrownBy(() -> parser.parse(input)).isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> {
            assertThat(failure.status()).isEqualTo(status);
            assertThat(failure.code()).as("fixture for status %s: %s", status, input).isEqualTo(code);
        });
    }

    private static void assertArtifact(Class<?> type, String artifact) {
        assertThat(type.getProtectionDomain().getCodeSource().getLocation().toExternalForm()).endsWith(artifact);
    }
}
