package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;
import top.egon.cola.platform.tianquan.shoubing.contract.ServiceTokenContext;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceOAuth2Client;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceTokenRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressMaterialFactoryTest.*;
import static top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressProvisionCommandFactoryTest.*;

class HttpDdcTenantIngressProvisioningClientTest {
    private static final String TEST_TOKEN = "test-service-token-secret-canary";
    private static final String POLICY_PROFILE = "b7a9fb1978b0e44ff424a879c69cfb596dc726b41b54259532bcb0d0f800eadd";
    @TempDir Path temporary;

    private final IdpServiceOAuth2Client oauth = mock(IdpServiceOAuth2Client.class);
    private final DdcTenantIngressProvisionCommandFactory commands = new DdcTenantIngressProvisionCommandFactory(MAPPER);
    private final DdcTenantIngressOwnerReceiptCodec receipts = new DdcTenantIngressOwnerReceiptCodec(MAPPER);

    @Test
    void postsOnlyTheFrozenFieldsAndUsesSeparateScopedCredentials() throws Exception {
        var command = command("create");
        try (TlsFixture server = new TlsFixture(temporary);
             var transport = client(server, Duration.ofSeconds(5))) {
            token();
            server.response.set(new ResponseVO(200, identity(command, null).toString(), false));
            assertThat(MAPPER.readTree(transport.validateIdentity(command)).path("outcome").asText()).isEqualTo("VALIDATED");
            server.response.set(new ResponseVO(200, identity(command, "CLIENTS").toString(), false));
            String canonicalReceipt = transport.executeIdentity(command, "CLIENTS");
            assertThat(receipts.readIdentity(command, canonicalReceipt, "CLIENTS"))
                    .isEqualTo(new DdcTenantIngressOwnerReceiptCodec.IdentityReceiptBO(ID, ADMIN));
            assertThatThrownBy(() -> receipts.readIdentity(command, canonicalReceipt, "IDENTITY"))
                    .isInstanceOf(DdcTenantIngressException.class);
            assertThatThrownBy(() -> receipts.readIdentity(command, " " + canonicalReceipt, "CLIENTS"))
                    .isInstanceOf(DdcTenantIngressException.class);
            server.response.set(new ResponseVO(200, authorization(command, "PROVISIONED").toString(), false));
            assertThat(MAPPER.readTree(transport.executeAuthorization(command, ID, ADMIN)).path("outcome").asText())
                    .isEqualTo("PROVISIONED");
            assertThat(server.requests).hasSize(3);
            var validate = server.requests.get(0);
            assertThat(validate.path()).isEqualTo(DdcTenantIngressProvisioningProperties.IDENTITY_VALIDATE);
            assertThat(validate.method()).isEqualTo("POST");
            assertThat(validate.bearer()).isEqualTo("Bearer " + TEST_TOKEN);
            assertThat(validate.body()).isEqualTo(MAPPER.readTree(commands.canonical(command)));
            assertThat(validate.body().has("step")).isFalse();
            assertThat(server.requests.get(1).body().path("step").asText()).isEqualTo("CLIENTS");
            assertThat(server.requests.get(2).path()).isEqualTo(DdcTenantIngressProvisioningProperties.AUTHORIZATION_EXECUTE);
            assertThat(server.requests.get(2).body().properties()).hasSize(9);
            assertThat(server.requests.get(2).body().path("identityTenantId").asText()).isEqualTo(ID);
            assertThat(server.requests.get(2).body().has("originChangeId")).isFalse();
            verify(oauth, org.mockito.Mockito.times(2)).authorizeBounded(eq(new IdpServiceTokenRequest("identity", "tianshu",
                    java.net.URI.create("https://identity.example.test/api"), ServiceTokenContext.PLATFORM, null,
                    Set.of(DdcTenantIngressProvisioningProperties.IDENTITY_SCOPE))), eq("https://idp.example.test/platform"), any());
            verify(oauth).authorizeBounded(eq(new IdpServiceTokenRequest("authority", "tianshu",
                    java.net.URI.create("https://authority.example.test/api"), ServiceTokenContext.PLATFORM, null,
                    Set.of(DdcTenantIngressProvisioningProperties.AUTHORIZATION_SCOPE))), eq("https://idp.example.test/platform"), any());
        }
    }

    @Test
    void rejectsChangedReceiptsAndUnexpectedStatusesWithoutLeakingBodies() throws Exception {
        var command = command("adopt");
        try (TlsFixture server = new TlsFixture(temporary);
             var transport = client(server, Duration.ofSeconds(5))) {
            token();
            var good = identity(command, "IDENTITY");
            assertRejected(transport, server, command, 200, good.deepCopy().put("identityTenantId", "22").toString(), 503);
            assertRejected(transport, server, command, 200, good.deepCopy().put("requestDigest", "f".repeat(64)).toString(), 503);
            assertRejected(transport, server, command, 200, good.deepCopy().put("privateKey", TEST_TOKEN).toString(), 503);
            assertRejected(transport, server, command, 200, good.toString().replace("\"changeId\":", "\"changeId\":\"101\",\"changeId\":"), 503);
            assertRejected(transport, server, command, 409, TEST_TOKEN, 409);
            assertRejected(transport, server, command, 401, TEST_TOKEN, 503);
            assertRejected(transport, server, command, 307, TEST_TOKEN, 503);
            assertThat(server.requests.stream().noneMatch(request -> "/redirected".equals(request.path()))).isTrue();
            assertRejected(transport, server, command, 200, "x".repeat(1_048_577), 503);
            server.response.set(new ResponseVO(200, authorization(command, "PROVISIONED").toString(), false));
            assertThatThrownBy(() -> transport.executeAuthorization(command, ID, null)).isInstanceOf(DdcTenantIngressException.class);
        }
    }

    @Test
    void requiresExactV2ApplicationOutcomesAndPreservesTheIdentityCommandDigest() throws Exception {
        var tenant = tenant("Tenant", true, "create", DdcTenantIngressCatalogGate.FULL_APPLICATIONS);
        var command = commands.current(document(tenant), tenant, "101", 1L, null);
        var good = authorization(command, "PROVISIONED")
                .put("policyProfileVersion", 2).put("policyProfileDigest", POLICY_PROFILE);
        var applications = good.putArray("applicationResults");
        applications.addObject().put("application", "portal").put("decision", "SKIP_DEFAULT_ROLE");
        applications.addObject().put("application", "tianquan-jianshen").put("decision", "SKIP_DEFAULT_ROLE");
        applications.addObject().put("application", "tianshu").put("decision", "INITIALIZED");
        applications.addObject().put("application", "yuheng").put("decision", "ALREADY_INITIALIZED");

        try (TlsFixture server = new TlsFixture(temporary);
             var transport = client(server, Duration.ofSeconds(5))) {
            token();
            server.response.set(new ResponseVO(200, good.toString(), false));
            String stored = transport.executeAuthorization(command, ID, ADMIN, POLICY_PROFILE);
            receipts.readAuthorization(stored, command, ID, POLICY_PROFILE);
            assertThatThrownBy(() -> receipts.readAuthorization(" " + stored, command, ID, POLICY_PROFILE))
                    .isInstanceOf(DdcTenantIngressException.class);
            var request = server.requests.getFirst().body();
            assertThat(request.properties()).hasSize(11);
            assertThat(request.path("policyProfileVersion").intValue()).isEqualTo(2);
            assertThat(request.path("policyProfileDigest").asText()).isEqualTo(POLICY_PROFILE);
            assertThat(request.path("requestDigest").asText()).isEqualTo(command.requestDigest());
            server.response.set(new ResponseVO(200, identity(command, "IDENTITY").toString(), false));
            transport.executeIdentity(command, "IDENTITY");
            var identity = server.requests.getLast().body();
            assertThat(identity.has("policyProfileVersion")).isFalse();
            assertThat(identity.has("policyProfileDigest")).isFalse();
            assertThat(identity.path("requestDigest")).isEqualTo(request.path("requestDigest"));

            var wrongDecision = good.deepCopy();
            ((ObjectNode) wrongDecision.path("applicationResults").get(0)).put("decision", "INITIALIZED");
            var wrongOrder = good.deepCopy();
            ((com.fasterxml.jackson.databind.node.ArrayNode) wrongOrder.path("applicationResults")).insert(0,
                    wrongOrder.path("applicationResults").get(1).deepCopy()).remove(2);
            for (var bad : List.of(authorization(command, "PROVISIONED"), good.deepCopy().put("policyProfileVersion", "2"),
                    good.deepCopy().put("policyProfileDigest", "f".repeat(64)), good.deepCopy().put("outcome", "PRESERVED"),
                    wrongDecision, wrongOrder)) {
                server.response.set(new ResponseVO(200, bad.toString(), false));
                assertThatThrownBy(() -> transport.executeAuthorization(command, ID, ADMIN, POLICY_PROFILE))
                        .isInstanceOf(DdcTenantIngressException.class);
            }
            server.response.set(new ResponseVO(200, good.toString(), false));
            assertThatThrownBy(() -> transport.executeAuthorization(command, ID, ADMIN))
                    .isInstanceOf(DdcTenantIngressException.class);
        }
    }

    @Test
    void rejectsAmbientSqlTransactionAndTimesOutAStalledBody() throws Exception {
        var command = command("create");
        try (TlsFixture server = new TlsFixture(temporary);
             var transport = client(server, Duration.ofSeconds(2))) {
            TransactionSynchronizationManager.setActualTransactionActive(true);
            try {
                assertThatThrownBy(() -> transport.validateIdentity(command)).isInstanceOf(DdcTenantIngressException.class);
                verifyNoInteractions(oauth);
                assertThat(server.requests).isEmpty();
            } finally {
                TransactionSynchronizationManager.setActualTransactionActive(false);
            }
            token();
            server.response.set(new ResponseVO(200, identity(command, null).toString(), true));
            long started = System.nanoTime();
            assertThatThrownBy(() -> transport.validateIdentity(command)).isInstanceOf(DdcTenantIngressException.class);
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(4));
            assertThat(server.requests).hasSize(1);
        }
    }

    private void token() {
        when(oauth.authorizeBounded(any(), eq("https://idp.example.test/platform"), any())).thenReturn(
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, TEST_TOKEN, Instant.EPOCH,
                        Instant.EPOCH.plusSeconds(300)));
    }

    private HttpDdcTenantIngressProvisioningClient client(TlsFixture server, Duration budget) {
        return new HttpDdcTenantIngressProvisioningClient(settings(server.origin()), oauth, commands, receipts, server.client(), budget, MAPPER);
    }

    private DdcTenantIngressProvisionCommandBO command(String mode) {
        var tenant = tenant("Tenant", true, mode, List.of("portal"));
        return commands.current(document(tenant), tenant, "101", 1L, null);
    }

    private static ObjectNode authorization(DdcTenantIngressProvisionCommandBO command, String outcome) {
        var json = MAPPER.createObjectNode().put("outcome", outcome).put("step", "AUTHORIZATION")
                .put("changeId", command.changeId()).put("bindingCode", command.bindingCode())
                .put("desiredRevision", command.desiredRevision()).put("requestDigest", command.requestDigest())
                .put("environment", command.environment()).put("identityTenantId", ID);
        command.applications().forEach(json.putArray("applications")::add);
        return json;
    }

    private static void assertRejected(HttpDdcTenantIngressProvisioningClient transport, TlsFixture server,
            DdcTenantIngressProvisionCommandBO command, int status, String response, int mapped) {
        server.response.set(new ResponseVO(status, response, false));
        assertThatThrownBy(() -> transport.executeIdentity(command, "IDENTITY"))
                .isInstanceOfSatisfying(DdcTenantIngressException.class, failure -> {
                    assertThat(failure.status()).isEqualTo(mapped);
                    assertThat(failure.getMessage()).doesNotContain(TEST_TOKEN);
                });
    }

    private static final class TlsFixture implements AutoCloseable {
        final List<RequestVO> requests = new CopyOnWriteArrayList<>();
        final AtomicReference<ResponseVO> response = new AtomicReference<>();
        private final HttpsServer server;
        private final SSLContext trust;
        private final java.util.concurrent.ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();

        TlsFixture(Path directory) throws Exception {
            Path store = directory.resolve("loopback.p12");
            var process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                    "-genkeypair", "-alias", "owner", "-storetype", "PKCS12", "-keystore", store.toString(),
                    "-storepass", "fixturepass", "-keypass", "fixturepass", "-keyalg", "RSA", "-keysize", "2048",
                    "-validity", "1", "-dname", "CN=127.0.0.1", "-ext", "SAN=ip:127.0.0.1")
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("TLS fixture keytool timeout");
            }
            if (process.exitValue() != 0) throw new IllegalStateException("TLS fixture keytool failed");
            char[] password = "fixturepass".toCharArray();
            var credentials = KeyStore.getInstance("PKCS12");
            try (var file = Files.newInputStream(store)) { credentials.load(file, password); }
            var keyManager = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keyManager.init(credentials, password);
            java.util.Arrays.fill(password, '\0');
            var serverContext = SSLContext.getInstance("TLS");
            serverContext.init(keyManager.getKeyManagers(), null, null);
            var trustStore = KeyStore.getInstance("PKCS12");
            trustStore.load(null, null);
            trustStore.setCertificateEntry("server", credentials.getCertificate("owner"));
            var trustManager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManager.init(trustStore);
            trust = SSLContext.getInstance("TLS");
            trust.init(null, trustManager.getTrustManagers(), null);
            server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setHttpsConfigurator(new HttpsConfigurator(serverContext));
            server.setExecutor(workers);
            server.createContext("/", exchange -> {
                try (exchange) {
                    JsonNode body = MAPPER.readTree(exchange.getRequestBody());
                    requests.add(new RequestVO(exchange.getRequestURI().getRawPath(), exchange.getRequestMethod(),
                            exchange.getRequestHeaders().getFirst("Authorization"), body));
                    ResponseVO fixture = response.get();
                    if (fixture.status() == 307) exchange.getResponseHeaders().add("Location", origin() + "/redirected");
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    byte[] bytes = fixture.body().getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(fixture.status(), bytes.length);
                    if (fixture.stalled()) {
                        exchange.getResponseBody().write(bytes[0]);
                        exchange.getResponseBody().flush();
                        try { Thread.sleep(6_000); }
                        catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return; }
                    } else {
                        exchange.getResponseBody().write(bytes);
                    }
                }
            });
            server.start();
        }

        String origin() { return "https://127.0.0.1:" + server.getAddress().getPort(); }

        HttpClient client() {
            return HttpClient.newBuilder().sslContext(trust).followRedirects(HttpClient.Redirect.NEVER)
                    .proxy(ProxySelector.of(null)).build();
        }

        @Override
        public void close() {
            server.stop(0);
            workers.shutdownNow();
        }
    }

    private record RequestVO(String path, String method, String bearer, JsonNode body) { }

    private record ResponseVO(int status, String body, boolean stalled) { }
}
