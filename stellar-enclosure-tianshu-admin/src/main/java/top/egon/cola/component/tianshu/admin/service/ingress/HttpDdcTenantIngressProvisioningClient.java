package top.egon.cola.component.tianshu.admin.service.ingress;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.EndpointBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressProvisionCommandBO;
import top.egon.cola.platform.tianquan.shoubing.starter.client.IdpServiceOAuth2Client;

import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.AUTHORIZATION_SCOPE;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.AUTHORIZATION_POLICY_PROFILE_VERSION;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.IDENTITY_SCOPE;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProvisioningProperties.IDENTITY_VALIDATE;

/** The dedicated owner transport. It does no SQL, and successful responses are fully verified. */
@Slf4j
public class HttpDdcTenantIngressProvisioningClient implements DdcTenantIngressProvisioningClient, AutoCloseable {
    private static final Duration DEFAULT_BUDGET = Duration.ofSeconds(5);
    private final DdcTenantIngressProvisioningProperties properties;
    private final IdpServiceOAuth2Client oauth;
    private final DdcTenantIngressProvisionCommandFactory commands;
    private final DdcTenantIngressOwnerReceiptCodec receipts;
    private final HttpClient client;
    private final Duration budget;
    private final ObjectMapper mapper;

    public HttpDdcTenantIngressProvisioningClient(DdcTenantIngressProvisioningProperties properties, IdpServiceOAuth2Client oauth,
            DdcTenantIngressProvisionCommandFactory commands, DdcTenantIngressOwnerReceiptCodec receipts, ObjectMapper mapper) {
        this(properties, oauth, commands, receipts, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).proxy(ProxySelector.of(null)).build(), DEFAULT_BUDGET, mapper);
    }

    HttpDdcTenantIngressProvisioningClient(DdcTenantIngressProvisioningProperties properties, IdpServiceOAuth2Client oauth,
            DdcTenantIngressProvisionCommandFactory commands, DdcTenantIngressOwnerReceiptCodec receipts, HttpClient client,
            Duration budget, ObjectMapper mapper) {
        this.properties = properties;
        this.oauth = oauth;
        this.commands = commands;
        this.receipts = receipts;
        this.client = client;
        this.budget = budget;
        this.mapper = mapper;
    }

    @Override
    public String validateIdentity(DdcTenantIngressProvisionCommandBO command) {
        rejectTransaction();
        var endpoint = properties.identityEndpoint();
        return invoke(endpoint, endpoint.url().resolve(IDENTITY_VALIDATE), IDENTITY_SCOPE, commands.canonical(command),
                value -> receipts.identity(value, command, null));
    }

    @Override
    public String executeIdentity(DdcTenantIngressProvisionCommandBO command, String step) {
        rejectTransaction();
        if (!"IDENTITY".equals(step) && !"CLIENTS".equals(step)) throw invalidCommand();
        var endpoint = properties.identityEndpoint();
        var payload = commands.wire(command).put("step", step).toString();
        return invoke(endpoint, endpoint.url(), IDENTITY_SCOPE, payload, value -> receipts.identity(value, command, step));
    }

    @Override
    public String executeAuthorization(DdcTenantIngressProvisionCommandBO command, String tenantId, String subject) {
        return executeAuthorization(command, tenantId, subject, null);
    }

    @Override
    public String executeAuthorization(DdcTenantIngressProvisionCommandBO command, String tenantId, String subject,
            String policyProfileDigest) {
        rejectTransaction();
        if (!DdcTenantIngressOwnerReceiptCodec.positiveLong(tenantId)
                || !Objects.equals(subject, command.initialAdminSubject())
                || command.identityTenantId() != null && !command.identityTenantId().equals(tenantId)
                || policyProfileDigest != null && (!policyProfileDigest.matches("[0-9a-f]{64}")
                        || !DdcTenantIngressCatalogGate.FULL_APPLICATIONS.equals(command.applications()))) {
            throw invalidCommand();
        }
        var payload = mapper.createObjectNode().put("changeId", command.changeId())
                .put("bindingCode", command.bindingCode()).put("desiredRevision", command.desiredRevision())
                .put("requestDigest", command.requestDigest()).put("environment", command.environment())
                .put("identityTenantId", tenantId).put("mode", command.mode()).put("adminSubject", subject);
        command.applications().forEach(payload.putArray("applications")::add);
        if (policyProfileDigest != null) {
            payload.put("policyProfileVersion", AUTHORIZATION_POLICY_PROFILE_VERSION).put("policyProfileDigest", policyProfileDigest);
        }
        var endpoint = properties.authorizationEndpoint();
        return invoke(endpoint, endpoint.url(), AUTHORIZATION_SCOPE, payload.toString(),
                value -> receipts.authorization(value, command, tenantId, policyProfileDigest));
    }

    private String invoke(EndpointBO endpoint, URI url, String scope, String payload, Function<byte[], String> validate) {
        long started = System.nanoTime();
        try {
            var authorization = endpoint.tokenRequest(scope);
            String expectedIssuer = endpoint.issuer().toASCIIString();
            var token = oauth.authorizeBounded(authorization, expectedIssuer, remaining(started));
            var request = HttpRequest.newBuilder(url).timeout(remaining(started))
                    .header("Authorization", "Bearer " + token.getTokenValue())
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .header("Accept", MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8)).build();
            var response = exchange(request, remaining(started));
            if (response.statusCode() == 409) throw new DdcTenantIngressException(409, "TENANT_INGRESS_OWNER_CONFLICT");
            if (response.statusCode() == 401) oauth.invalidateBounded(authorization, expectedIssuer, remaining(started));
            var types = response.headers().allValues("Content-Type");
            if (response.statusCode() != 200 || types.size() != 1
                    || !MediaType.APPLICATION_JSON.includes(MediaType.parseMediaType(types.getFirst()))) {
                throw unavailable();
            }
            String accepted = validate.apply(response.body());
            remaining(started);
            return accepted;
        } catch (DdcTenantIngressException rejected) {
            throw rejected;
        } catch (RuntimeException failure) {
            log.debug("Tenant ingress owner transport failed type={}", failure.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private HttpResponse<byte[]> exchange(HttpRequest request, Duration timeout) {
        var response = client.sendAsync(request, info -> HttpResponse.BodySubscribers.limiting(
                HttpResponse.BodySubscribers.ofByteArray(), DdcTenantIngressOwnerReceiptCodec.MAX_RESPONSE_BYTES));
        try {
            return response.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException interrupted) {
            response.cancel(true);
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (TimeoutException expired) {
            response.cancel(true);
            throw unavailable();
        } catch (ExecutionException failure) {
            throw unavailable();
        }
    }

    private Duration remaining(long started) {
        long remaining = budget.toNanos() - (System.nanoTime() - started);
        if (remaining <= 0) throw unavailable();
        return Duration.ofNanos(remaining);
    }

    private static void rejectTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new DdcTenantIngressException(503, "TENANT_INGRESS_OWNER_CALL_INSIDE_TRANSACTION");
        }
    }

    private static DdcTenantIngressException invalidCommand() {
        return new DdcTenantIngressException(409, "TENANT_INGRESS_OWNER_COMMAND_MISMATCH");
    }

    private static DdcTenantIngressException unavailable() {
        return new DdcTenantIngressException(503, "TENANT_INGRESS_OWNER_UNAVAILABLE");
    }

    @Override
    public void close() {
        client.shutdownNow();
    }
}
