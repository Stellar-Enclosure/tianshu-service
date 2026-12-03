package top.egon.cola.component.tianshu.admin.model.event;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/** Immutable hint to re-read the current accepted tenant ingress revision. */
public record DdcTenantIngressChangedEvent(
        @NotBlank @Pattern(regexp = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}") String eventId,
        @Min(1) @Max(1) int schemaVersion,
        @NotBlank @Pattern(regexp = "test") String environment,
        @NotBlank @Pattern(regexp = "(?=.{3,32}$)(?!auth-)[a-z][a-z0-9]*(?:-[a-z0-9]+)*") String bindingCode,
        @NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") @DecimalMax("9223372036854775807") String desiredRevision,
        @NotNull @JsonFormat(shape = JsonFormat.Shape.STRING) Instant occurredAt) {

    public static final String CHANNEL = "tianshu.tenant-ingress.v1";
    public static final int SCHEMA_VERSION = 1;

    public static String eventId(long ownerDataTenantId, String changeId, int attempt, String code) {
        String identity = CHANNEL + "/" + ownerDataTenantId + "/" + changeId + "/" + attempt + "/" + code;
        return UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public static String catalogContinuationId(long ownerDataTenantId, String changeId, long revision, int attempt, String code) {
        String identity = eventId(ownerDataTenantId, changeId, attempt, code) + "/catalog-continuation/" + revision;
        return UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
