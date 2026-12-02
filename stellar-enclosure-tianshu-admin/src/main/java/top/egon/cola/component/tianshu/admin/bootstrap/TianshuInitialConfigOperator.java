package top.egon.cola.component.tianshu.admin.bootstrap;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.sql.DataSource;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.baomidou.mybatisplus.autoconfigure.*;
import org.mybatis.spring.annotation.MapperScan;
import org.slf4j.MDC;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.annotation.*;
import org.springframework.core.AliasRegistry;
import org.springframework.core.env.*;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.common.id.autoconfigure.IdGeneratorAutoConfiguration;
import top.egon.cola.component.common.mybatis.autoconfigure.*;
import top.egon.cola.component.common.mybatis.operationlog.*;
import top.egon.cola.component.outbox.autoconfigure.*;
import top.egon.cola.component.outbox.migration.OutboxManagedDdlInitializer;
import top.egon.cola.component.tianshu.admin.config.*;
import top.egon.cola.component.tianshu.admin.dao.DdcConfigItemMapper;
import top.egon.cola.component.tianshu.admin.kubernetes.DdcKubernetesApiClient;
import top.egon.cola.component.tianshu.admin.model.bo.*;
import top.egon.cola.component.tianshu.admin.model.convertor.*;
import top.egon.cola.component.tianshu.admin.model.dto.*;
import top.egon.cola.component.tianshu.admin.outbox.DdcOperationLogOutboxAdapter;
import top.egon.cola.component.tianshu.admin.repository.*;
import top.egon.cola.component.tianshu.admin.repository.impl.*;
import top.egon.cola.component.tianshu.admin.security.ingress.DdcTenantIngressAccessPolicy;
import top.egon.cola.component.tianshu.admin.security.tenancy.*;
import top.egon.cola.component.tianshu.admin.service.config.DdcConfigService;
import top.egon.cola.component.tianshu.admin.service.notification.DdcConfigDispatchDeliveryHandler;
import top.egon.cola.component.tianshu.admin.service.publish.*;
import top.egon.cola.component.tianshu.format.DdcConfigCanonicalJson;
import top.egon.cola.component.tianshu.model.config.DdcConfigScopeVO;

/** Scratch-only operator prototype. No component scan, HTTP listener, SQL data writes or fixture services. */
public final class TianshuInitialConfigOperator {
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final String MP = "egon.cola.component.mybatis-plus.";
    private static final String OB = "egon.cola.component.transactional-outbox.";
    private static final String ADM = "egon.cola.component.tianshu.admin.";
    private static final int MAX = 1_048_576;

    public record Candidate(String appCode, String contentFile, String contentSha256, String changeId) {}
    public record Command(int schemaVersion, String operationId, String operatorId, String expiresAt,
            String clusterId, String namespace, String jobName, String jobUid, String serviceAccountName,
            String databaseName, String databaseOid, String databaseUser, String routeFingerprint,
            String tenantId, String identityTenantId, String privateConfigFile, String privateConfigSha256,
            String publicationPolicyFile, String publicationPolicySha256, List<Candidate> candidates) {}

    public static void main(String[] arguments) {
        PrintStream status = System.out;
        // Native exception/property-binding logs may contain source-bearing values. Emit only finite status codes.
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));
        System.setErr(new PrintStream(OutputStream.nullOutputStream()));
        var deadline = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon(true).factory());
        deadline.schedule(() -> { status.println("CONFIG_OPERATOR_DEADLINE_EXCEEDED"); Runtime.getRuntime().halt(124); }, 150, TimeUnit.SECONDS);
        try {
            if (arguments.length == 1 && "--help".equals(arguments[0])) {
                status.println("--command-file /absolute/private/command.json --receipt-file /absolute/private/receipt.json [--check-inputs]");
                return;
            }
            boolean inputsOnly = arguments.length == 5 && "--check-inputs".equals(arguments[4]);
            require((arguments.length == 4 || inputsOnly) && "--command-file".equals(arguments[0])
                    && "--receipt-file".equals(arguments[2]), "INVOCATION_INVALID");
            Path commandFile = Path.of(arguments[1]);
            Path receiptFile = Path.of(arguments[3]);
            byte[] raw = privateBytes(commandFile);
            Command command = JSON.readValue(raw, Command.class);
            String commandDigest = sha(raw);
            validateCommand(command);
            validateReceiptBeforeStarting(receiptFile, commandDigest);
            byte[] settings = privateBytes(Path.of(command.privateConfigFile()));
            require(command.privateConfigSha256().equals(sha(settings)), "SETTINGS_HASH_MISMATCH");
            require(command.publicationPolicySha256().equals(sha(privateBytes(Path.of(command.publicationPolicyFile())))), "POLICY_HASH_MISMATCH");
            Map<String, String> bodies = new LinkedHashMap<>();
            for (var candidate : command.candidates()) {
                byte[] bytes = privateBytes(Path.of(candidate.contentFile()));
                require(candidate.contentSha256().equals(sha(bytes)), "CONTENT_HASH_MISMATCH");
                bodies.put(candidate.appCode(), new String(bytes, StandardCharsets.UTF_8));
            }
            var environment = new StandardEnvironment();
            environment.setActiveProfiles("tianshu-initial-config-operator");
            var sources = new YamlPropertySourceLoader().load("operator-private-settings", new ByteArrayResource(settings));
            for (int i = sources.size() - 1; i >= 0; i--) environment.getPropertySources().addFirst(sources.get(i));
            Arrays.fill(settings, (byte) 0);
            validateSettings(command, environment);
            finitePolicyDocument(command);
            if (inputsOnly) { status.println("CONFIG_OPERATOR_INPUTS_VALID_NO_CONTEXT_OR_NETWORK"); return; }
            require(!"true".equalsIgnoreCase(System.getenv("CI")), "CI_EXECUTION_FORBIDDEN");
            verifyOperatorJobAndTargets(command, environment);
            try (var context = new AnnotationConfigApplicationContext()) {
                context.setAllowBeanDefinitionOverriding(false);
                // Match the production component-scan names used by repository qualifiers.
                context.setBeanNameGenerator(new AnnotationBeanNameGenerator());
                context.setEnvironment(environment);
                context.register(OperatorApplication.class);
                context.refresh();
                context.getBean(IdGeneratorAutoConfiguration.class).assertRedisLeaseAvailable();
                verifyDatabaseIdentity(command, context);
                var tenants = context.getBean(DdcTenantRegistry.class);
                var tenant = tenants.requireEnabledTenant(Long.parseLong(command.tenantId()));
                require(command.identityTenantId().equals(tenant.getIdentityTenantId()), "TENANT_MISMATCH");
                var actor = new DdcTenantContextDTO(tenant.getTenantId(), tenant.getIdentityTenantId(), "operator:" + command.operatorId());
                var transactions = new TransactionTemplate(context.getBean("transactionManager", PlatformTransactionManager.class));
                transactions.setTimeout(30);
                transactions.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
                List<Map<String, Object>> results = context.getBean(DdcTenantContextExecutor.class).call(actor, () ->
                    transactions.execute(tx -> {
                        var result = new ArrayList<Map<String, Object>>();
                        // Preflight every candidate before any create; one outer transaction joins native create/publish.
                        for (var candidate : command.candidates()) preflight(command, candidate, bodies.get(candidate.appCode()), actor, context);
                        for (var candidate : command.candidates()) result.add(publish(command, candidate, bodies.get(candidate.appCode()), actor, context));
                        return List.copyOf(result);
                    }));
                require(results != null && results.size() == command.candidates().size(), "COMMIT_UNCONFIRMED");
                // Re-read the committed native outcomes in a new transaction before publishing a local receipt.
                var confirmed = context.getBean(DdcTenantContextExecutor.class).call(actor, () -> transactions.execute(tx -> {
                    var evidence = new ArrayList<Map<String, Object>>();
                    for (var candidate : command.candidates()) {
                        preflight(command, candidate, bodies.get(candidate.appCode()), actor, context);
                        var task = context.getBean(DdcPublishTaskRepository.class).findByChangeId(candidate.changeId()).orElseThrow();
                        require(Long.valueOf(2).equals(task.getTargetVersion()), "COMMIT_UNCONFIRMED");
                        evidence.add(nativeEvidence(task, context, actor));
                    }
                    return evidence;
                }));
                var receipt = JSON.createObjectNode().put("schemaVersion", 1).put("operationId", command.operationId())
                        .put("commandSha256", commandDigest).put("routeFingerprint", command.routeFingerprint());
                receipt.set("nativePublications", JSON.valueToTree(confirmed));
                writeReceipt(receiptFile, JSON.writeValueAsBytes(receipt), commandDigest);
                status.println("CONFIG_OPERATOR_NATIVE_PUBLICATIONS_COMMITTED");
            }
        } catch (Throwable rejected) {
            // Do not print messages/causes: JDBC, YAML and Spring binding errors can retain private input.
            status.println(rejected instanceof GuardRejected guard ? "CONFIG_OPERATOR_REJECTED:" + guard.getMessage()
                    : "CONFIG_OPERATOR_REJECTED_OR_COMMIT_UNCONFIRMED:" + rejected.getClass().getSimpleName());
            printSafeDependency(status, rejected);
            System.exit(1);
        } finally { deadline.shutdownNow(); }
    }

    private static void printSafeDependency(PrintStream status, Throwable failure) {
        Throwable cause = failure;
        for (int depth = 0; cause != null && depth < 12; depth++, cause = cause.getCause()) {
            if (cause instanceof BeanCreationException bean && safeBeanName(bean.getBeanName())) {
                status.println("CONFIG_OPERATOR_FAILED_BEAN:" + bean.getBeanName());
            }
            if (cause instanceof NoSuchBeanDefinitionException missing && missing.getBeanType() != null) {
                String type = missing.getBeanType().getName();
                if (safeBeanName(type)) status.println("CONFIG_OPERATOR_MISSING_TYPE:" + type);
            }
        }
        if (failure.getCause() != null) {
            status.println("CONFIG_OPERATOR_CAUSE_TYPE:" + failure.getCause().getClass().getSimpleName());
        }
    }

    private static boolean safeBeanName(String value) {
        return value != null && value.matches("[A-Za-z0-9_.$-]{1,180}");
    }

    private static void validateCommand(Command c) {
        require(c.schemaVersion() == 1 && UUID.fromString(c.operationId()).toString().equals(c.operationId()), "COMMAND_INVALID");
        require(c.operatorId() != null && c.operatorId().matches("[A-Za-z0-9][A-Za-z0-9._@-]{0,95}"), "OPERATOR_INVALID");
        Instant expiration = Instant.parse(c.expiresAt());
        require(expiration.isAfter(Instant.now()) && expiration.isBefore(Instant.now().plusSeconds(900)), "AUTHORIZATION_EXPIRED");
        require("pveprod".equals(c.clusterId()) && "stellar-platform-test".equals(c.namespace())
                && "stellar-config-bootstrap".equals(c.serviceAccountName()), "TARGET_INVALID");
        require(c.jobName().matches("stellar-config-bootstrap-[a-z0-9-]+") && c.jobUid().matches("[0-9a-f-]{36}"), "JOB_INVALID");
        require("tianshu_test".equals(c.databaseName()) && "tianshu_runtime".equals(c.databaseUser()), "DATABASE_INVALID");
        decimal(c.databaseOid()); decimal(c.tenantId()); token(c.identityTenantId());
        digest(c.routeFingerprint()); digest(c.privateConfigSha256()); digest(c.publicationPolicySha256());
        require(c.candidates() != null && c.candidates().size() == 2, "FINITE_TARGETS_REQUIRED");
        var apps = new HashSet<String>(); var changes = new HashSet<String>();
        for (var candidate : c.candidates()) {
            require(Set.of("tianquan-shoubing", "tianquan-jianshen").contains(candidate.appCode()) && apps.add(candidate.appCode())
                    && changes.add(candidate.changeId()), "FINITE_TARGETS_REQUIRED");
            decimal(candidate.changeId()); digest(candidate.contentSha256());
        }
    }

    private static void validateSettings(Command c, ConfigurableEnvironment e) {
        exact(e, MP + "ddl.enabled", "false");
        exact(e, MP + "operation-log.enabled", "true");
        exact(e, MP + "operation-log.write-mode", "OUTBOX");
        exact(e, MP + "operation-log.source-service", "tianshu-admin");
        exact(e, MP + "operation-log.target.enabled", "false");
        exact(e, OB + "enabled", "true"); exact(e, OB + "polling.enabled", "false");
        exact(e, OB + "dispatch.consumption-enabled", "false"); exact(e, OB + "cleanup.enabled", "false");
        exact(e, OB + "retry.recover-exhausted", "false"); exact(e, OB + "storage.validate-schema", "true");
        exact(e, OB + "storage.mp.auto-initialize-ddl", "false");
        exact(e, "egon.cola.component.id.enabled", "true"); exact(e, "egon.cola.component.id.redis.require-lease", "true");
        require(!e.containsProperty("egon.cola.component.id.machine-id"), "STATIC_ID_FORBIDDEN");
        exact(e, ADM + "config-publication.policy-file", c.publicationPolicyFile());
        exact(e, ADM + "config-publication.policy-sha256", c.publicationPolicySha256());
        String url = e.getRequiredProperty(MP + "sharding.data-sources[0].jdbc-url");
        URI db = URI.create(url.substring("jdbc:".length()));
        require(url.startsWith("jdbc:postgresql://") && db.getHost().equals("pg-test-rw.data-test.svc.cluster.local")
                && db.getPath().equals("/tianshu_test") && db.getUserInfo() == null
                && Arrays.asList(db.getQuery().split("&")).contains("sslmode=verify-full")
                && Arrays.stream(db.getQuery().split("&")).filter(q -> q.startsWith("sslmode=")).count() == 1
                && Arrays.stream(db.getQuery().split("&")).anyMatch(q -> q.startsWith("sslrootcert=/")), "VERIFY_FULL_DATABASE_REQUIRED");
        exact(e, MP + "sharding.data-sources[0].username", c.databaseUser());
        String nodes = e.getRequiredProperty("STELLAR_SHARED_ID_REDIS_ENDPOINTS");
        require(!nodes.isBlank() && Arrays.stream(nodes.split(",")).allMatch(node -> node.startsWith("rediss://")), "TLS_ID_AUTHORITY_REQUIRED");
        e.getRequiredProperty("STELLAR_SHARED_ID_AUTHORITY_CONFIG_FILE");
    }

    private static void verifyOperatorJobAndTargets(Command c, Environment e) throws Exception {
        String podName = requiredEnvironment("POD_NAME"); String podUid = requiredEnvironment("POD_UID");
        require(c.namespace().equals(requiredEnvironment("POD_NAMESPACE")), "OPERATOR_NAMESPACE_MISMATCH");
        try (var api = new DdcKubernetesApiClient(URI.create("https://kubernetes.default.svc"),
                Path.of("/var/run/stellar/kube/ca.crt"), Path.of("/var/run/stellar/kube/token"), JSON, Duration.ofSeconds(5), MAX)) {
            JsonNode pod = api.pod(c.namespace(), podName);
            require(podUid.equals(pod.path("metadata").path("uid").asText())
                    && c.serviceAccountName().equals(pod.path("spec").path("serviceAccountName").asText())
                    && pod.path("spec").path("nodeName").asText().matches("(?:worker|infra)[0-9]{2}")
                    && c.operationId().equals(pod.path("metadata").path("labels").path("stellar.io/operator-operation-id").asText()), "OPERATOR_POD_MISMATCH");
            var owners = pod.path("metadata").path("ownerReferences");
            require(owners.size() == 1 && "Job".equals(owners.get(0).path("kind").asText())
                    && c.jobName().equals(owners.get(0).path("name").asText()) && c.jobUid().equals(owners.get(0).path("uid").asText())
                    && owners.get(0).path("controller").asBoolean(), "OPERATOR_JOB_UID_MISMATCH");
            var policy = finitePolicyDocument(c);
            for (var p : policy.path("policies")) for (var t : p.path("targetBindings")) {
                String app = p.path("scope").path("appCode").asText();
                String expected = "tianquan-shoubing".equals(app) ? "tianquan-shoubing-stable" : "tianquan-jianshen";
                require("stellar-permission-test".equals(t.path("kubernetesNamespace").asText())
                        && expected.equals(t.path("workloadName").asText()) && "Deployment".equals(t.path("workloadKind").asText())
                        && c.clusterId().equals(t.path("clusterId").asText()), "WORKLOAD_TARGET_INVALID");
                var deployment = api.deployment("stellar-permission-test", expected);
                require(t.path("workloadUid").asText().equals(deployment.path("metadata").path("uid").asText()), "WORKLOAD_UID_MISMATCH");
            }
        }
    }

    private static JsonNode finitePolicyDocument(Command c) throws IOException {
        byte[] bytes = privateBytes(Path.of(c.publicationPolicyFile()));
        require(c.publicationPolicySha256().equals(sha(bytes)), "POLICY_HASH_MISMATCH");
        JsonNode document = JSON.readTree(bytes);
        require("1".equals(document.path("schemaVersion").asText()) && document.path("policies").isArray()
                && document.path("policies").size() == 2, "FINITE_POLICIES_REQUIRED");
        var registeredApps = new HashSet<String>();
        for (var p : document.path("policies")) {
            String app = p.path("scope").path("appCode").asText();
            require(Set.of("tianquan-shoubing", "tianquan-jianshen").contains(app) && registeredApps.add(app)
                    && p.path("targetBindings").isArray() && p.path("targetBindings").size() == 1
                    && "permission".equals(p.path("scope").path("bizCode").asText()) && "test".equals(p.path("scope").path("env").asText())
                    && "application.yml".equals(p.path("scope").path("resourceName").asText())
                    && c.tenantId().equals(p.path("scope").path("tenantId").asText()), "FINITE_POLICIES_REQUIRED");
        }
        return document;
    }

    private static void verifyDatabaseIdentity(Command c, AnnotationConfigApplicationContext context) throws Exception {
        String fingerprint = context.getBean("egonColaShardingRouteFingerprint", String.class);
        require(c.routeFingerprint().equals(fingerprint), "ROUTE_FINGERPRINT_MISMATCH");
        DataSource primary = context.getBean(OutboxManagedDdlInitializer.class).physicalMetadataDataSource(fingerprint);
        try (var connection = primary.getConnection()) {
            connection.setReadOnly(true);
            try (var query = connection.prepareStatement("SELECT current_database(),current_user,d.oid::text,r.rolsuper,r.rolcreatedb,r.rolcreaterole FROM pg_database d JOIN pg_roles r ON r.rolname=current_user WHERE d.datname=current_database()")) {
                query.setQueryTimeout(5);
                try (var rows = query.executeQuery()) {
                    require(rows.next() && c.databaseName().equals(rows.getString(1)) && c.databaseUser().equals(rows.getString(2))
                            && c.databaseOid().equals(rows.getString(3)) && !rows.getBoolean(4) && !rows.getBoolean(5)
                            && !rows.getBoolean(6) && !rows.next(), "DATABASE_IDENTITY_MISMATCH");
                }
            }
        }
    }

    private static void preflight(Command c, Candidate candidate, String body, DdcTenantContextDTO actor,
            AnnotationConfigApplicationContext context) {
        var scope = new DdcConfigScopeVO(c.tenantId(), "permission", "test", candidate.appCode(), "application.yml");
        var policy = context.getBean(DdcConfigManifestFactory.PublicationPolicyResolver.class).require(actor, scope);
        require(policy.targetBindings().size() == 1, "ONE_TARGET_REQUIRED");
        var item = context.getBean(DdcConfigItemRepository.class)
                .findByBizCodeAndEnvAndAppCodeAndResourceName("permission", "test", candidate.appCode(), "application.yml");
        var task = context.getBean(DdcPublishTaskRepository.class).findByChangeId(candidate.changeId());
        if (item.isEmpty()) { require(task.isEmpty(), "CHANGE_ID_ALREADY_USED"); return; }
        DdcConfigItemBO found = item.orElseThrow();
        require(marker(c, candidate).equals(found.getDescription()) && body.equals(found.getContent())
                && Boolean.TRUE.equals(found.getEnabled()) && !Boolean.TRUE.equals(found.getDeleted())
                && "yaml".equalsIgnoreCase(found.getFormat()), "EXISTING_CANDIDATE_CONFLICT");
        if (task.isEmpty()) {
            require(Long.valueOf(1).equals(found.getCurrentVersion()) && found.getPublishedVersion() == null, "EXISTING_CANDIDATE_CONFLICT");
            return;
        }
        var previous = task.orElseThrow();
        require(Long.valueOf(2).equals(found.getCurrentVersion()) && Long.valueOf(2).equals(found.getPublishedVersion())
                && found.getId().equals(previous.getConfigItemId()) && Long.valueOf(2).equals(previous.getTargetVersion())
                && Integer.valueOf(1).equals(previous.getAttemptCount()) && DdcPendingPublishDispatcher.isNative(previous), "EXISTING_PUBLICATION_CONFLICT");
        var version = context.getBean(DdcConfigVersionRepository.class).findByConfigItemIdAndRevision(found.getId(), 2L).orElseThrow();
        var factory = context.getBean(DdcConfigManifestFactory.class);
        require(factory.freeze(actor, found, 2, body, true, policy).manifest().equals(factory.materialize(version, scope).manifest()), "IMMUTABLE_CANDIDATE_CONFLICT");
    }

    private static Map<String, Object> publish(Command c, Candidate candidate, String body, DdcTenantContextDTO actor,
            AnnotationConfigApplicationContext context) {
        var configs = context.getBean(DdcConfigService.class);
        var existing = configs.find("permission", "test", candidate.appCode());
        if (existing.isEmpty()) configs.create(new DdcConfigCreateRequest().setBizCode("permission").setEnv("test")
                .setAppCode(candidate.appCode()).setResourceName("application.yml").setFormat("yaml")
                .setContent(body).setDescription(marker(c, candidate)), actor.actor());
        var request = new DdcPublishRequest();
        request.setChangeId(candidate.changeId()); request.setBizCode("permission"); request.setEnv("test");
        request.setAppCode(candidate.appCode()); request.setResourceName("application.yml"); request.setFormat("yaml");
        request.setContent(body); request.setExpectedVersion(1L); request.setTimeoutMs(30000L);
        context.getBean(DdcPublishService.class).publish(request, actor.actor());
        return Map.of("appCode", candidate.appCode(), "changeId", candidate.changeId());
    }

    private static Map<String, Object> nativeEvidence(DdcPublishTaskBO task, AnnotationConfigApplicationContext context, DdcTenantContextDTO actor) {
        var version = context.getBean(DdcConfigVersionRepository.class).findByConfigItemIdAndRevision(task.getConfigItemId(), task.getTargetVersion()).orElseThrow();
        var baseline = context.getBean(DdcConfigManifestFactory.class).materialize(version,
                new DdcConfigScopeVO(Long.toString(actor.tenantId()), task.getBizCode(), task.getEnv(), task.getAppCode(), task.getResourceName())).baseline();
        return Map.of("appCode", task.getAppCode(), "changeId", task.getChangeId(), "configId", Long.toString(task.getConfigItemId()),
                "revision", Long.toString(task.getTargetVersion()), "status", task.getStatus(), "contentSha256", baseline.getContentSha256(),
                "restartDigest", baseline.getRestartDigest(), "nativeManifestSha256", sha(DdcConfigCanonicalJson.canonicalBytes(version.getManifestJson())));
    }

    private static void validateReceiptBeforeStarting(Path output, String digest) throws IOException {
        require(output.isAbsolute() && output.getParent() != null && !Files.isSymbolicLink(output), "RECEIPT_PATH_INVALID");
        validateOutputParent(output.getParent());
        if (Files.exists(output, LinkOption.NOFOLLOW_LINKS))
            require(digest.equals(JSON.readTree(privateBytes(output)).path("commandSha256").asText()), "RECEIPT_CONFLICT");
    }
    private static void writeReceipt(Path output, byte[] receipt, String digest) throws IOException {
        validateReceiptBeforeStarting(output, digest);
        if (Files.exists(output, LinkOption.NOFOLLOW_LINKS)) return;
        var parent = output.getParent();
        Path temporary = Files.createTempFile(parent, ".config-operator-receipt-", ".tmp", PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        try { Files.write(temporary, receipt); Files.createLink(output, temporary); }
        finally { Files.deleteIfExists(temporary); }
    }
    private static void validateOutputParent(Path directory) throws IOException {
        require(!Files.isSymbolicLink(directory) && directory.toRealPath().equals(directory), "RECEIPT_DIRECTORY_INVALID");
        var owner = directory.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(System.getProperty("user.name"));
        for (Path ancestor = directory; ancestor != null; ancestor = ancestor.getParent()) {
            var attrs = Files.readAttributes(ancestor, java.nio.file.attribute.PosixFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            boolean root = ((Number) Files.getAttribute(ancestor, "unix:uid", LinkOption.NOFOLLOW_LINKS)).longValue() == 0;
            boolean writable = attrs.permissions().stream().anyMatch(p -> p == java.nio.file.attribute.PosixFilePermission.GROUP_WRITE || p == java.nio.file.attribute.PosixFilePermission.OTHERS_WRITE);
            boolean sticky = !ancestor.equals(directory) && root && (((Number) Files.getAttribute(ancestor, "unix:mode", LinkOption.NOFOLLOW_LINKS)).intValue() & 01000) != 0;
            require(attrs.isDirectory() && (attrs.owner().equals(owner) || root) && (!writable || sticky), "RECEIPT_DIRECTORY_INVALID");
            if (ancestor.equals(directory)) require(attrs.owner().equals(owner) && attrs.permissions().stream().noneMatch(p -> p.name().startsWith("GROUP_") || p.name().startsWith("OTHERS_")), "RECEIPT_DIRECTORY_INVALID");
        }
    }
    private static byte[] privateBytes(Path file) throws IOException { return DdcPermissionMetadataBootstrapCli.privateBytes(file, MAX); }
    private static String marker(Command c, Candidate candidate) { return "stellar-native-config-bootstrap:" + c.operationId() + ":" + candidate.contentSha256(); }
    private static String sha(byte[] bytes) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); } catch (Exception impossible) { throw new IllegalStateException("SHA256_UNAVAILABLE"); } }
    private static void require(boolean condition, String reason) { if (!condition) throw new GuardRejected(reason); }
    private static final class GuardRejected extends IllegalStateException { private GuardRejected(String reason) { super(reason); } }
    private static void exact(Environment environment, String key, String expected) { require(expected.equals(environment.getRequiredProperty(key)), "GUARD_PROPERTY_MISMATCH"); }
    private static void digest(String value) { require(value != null && value.matches("[0-9a-f]{64}"), "HASH_INVALID"); }
    private static void decimal(String value) { require(value != null && value.matches("[1-9][0-9]{0,18}") && Long.parseLong(value) > 0, "ID_INVALID"); }
    private static void token(String value) { require(value != null && value.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}"), "TOKEN_INVALID"); }
    private static String requiredEnvironment(String name) { String value = System.getenv(name); require(value != null && !value.isBlank(), "POD_IDENTITY_REQUIRED"); return value; }

    @Configuration(proxyBeanMethods = false)
    @Profile("tianshu-initial-config-operator")
    @ImportAutoConfiguration({Jackson2AutoConfiguration.class, ValidationAutoConfiguration.class, AopAutoConfiguration.class,
            IdGeneratorAutoConfiguration.class, EgonColaMybatisPlusAutoConfiguration.class, EgonColaShardingAutoConfiguration.class,
            MybatisPlusInnerInterceptorAutoConfiguration.class, MybatisPlusAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class, TransactionAutoConfiguration.class,
            TransactionalOutboxAutoConfiguration.class, OutboxStateMachineAutoConfiguration.class, OutboxMybatisPlusAutoConfiguration.class,
            EgonOperationLogAutoConfiguration.class})
    @EnableConfigurationProperties({DdcAdminProperties.class, DdcTenantAdminProperties.class})
    @MapperScan(basePackageClasses = DdcConfigItemMapper.class, lazyInitialization = "true")
    @Import({DdcTenantRegistry.class, DdcTenantContextExecutor.class, DdcTenantIngressAccessPolicy.class,
            DdcConfigPublicationPolicyConfiguration.class,
            DdcConfigDeliveryPersistenceConfiguration.class, DdcDatabaseReadyValidator.class,
            DdcOutboxConfiguration.class,
            DdcOperationLogOutboxAdapter.ProducerConfiguration.class,
            DdcConfigItemRepositoryImpl.class, DdcConfigItemConverterImpl.class,
            DdcConfigVersionRepositoryImpl.class, DdcConfigVersionConverterImpl.class,
            DdcPublishTaskRepositoryImpl.class, DdcPublishTaskConverterImpl.class,
            DdcNamespaceEnvAppBindingRepositoryImpl.class, DdcNamespaceEnvAppBindingConverterImpl.class,
            DdcConfigDispatchEventConverterImpl.class, DdcConfigDispatchDeliveryHandler.class,
            DdcConfigManifestFactory.class, DdcConfigService.class, DdcPublishService.class,
            DdcPendingPublishDispatcher.class, PublishFailureRecorder.class})
    public static class OperatorApplication {
        @Bean static BeanFactoryPostProcessor managedJacksonMapperAlias() {
            return beans -> {
                String[] names = beans.getBeanNamesForType(ObjectMapper.class, true, false);
                require(names.length == 1 && beans instanceof AliasRegistry, "JSON_MAPPER_AMBIGUOUS");
                if (!beans.containsBean("jacksonObjectMapper")) ((AliasRegistry) beans).registerAlias(names[0], "jacksonObjectMapper");
            };
        }
        @Bean("operationLogContextProvider") Supplier<OperationLogContextDTO> operatorAuditContext() {
            return () -> new OperationLogContextDTO(Long.valueOf(MDC.get("tenantId")), "SYSTEM", MDC.get("userId"), null,
                    "JOB", null, null, null, null, null, null);
        }
        @Bean("operatorManagedIdAuthorityReadiness") SmartInitializingSingleton managedIdReadiness(IdGeneratorAutoConfiguration ids) {
            return ids::assertRedisLeaseAvailable;
        }
    }
}
