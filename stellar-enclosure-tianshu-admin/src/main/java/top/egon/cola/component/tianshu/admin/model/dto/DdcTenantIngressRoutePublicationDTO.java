package top.egon.cola.component.tianshu.admin.model.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Private service wire for reading and observing the accepted route publication. */
public final class DdcTenantIngressRoutePublicationDTO {
    private static final String ID = "[1-9][0-9]{0,18}";
    private static final String CODE = "[a-z][a-z0-9-]{1,30}[a-z0-9]";
    private static final String DIGEST = "[0-9a-f]{64}";
    private static final String NONCE = "[A-Za-z0-9_-]{16,128}";
    private static final String INSTANCE = "[A-Za-z0-9._-]{1,128}:[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";
    private static final String REPORT = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";

    private DdcTenantIngressRoutePublicationDTO() { }

    public enum ActionEnum {
        FINALIZE("FINALIZE"),
        OBSERVE("OBSERVE"),
        STOP_RENEWAL("STOP_RENEWAL"),
        RETIRE("RETIRE");

        private final String code;

        ActionEnum(String code) {
            this.code = code;
        }

        @JsonValue
        public String getCode() {
            return code;
        }

        @JsonCreator
        public static ActionEnum fromCode(String code) {
            for (var value : values()) {
                if (value.code.equals(code)) return value;
            }
            throw new IllegalArgumentException("TENANT_INGRESS_ROUTE_ACTION_INVALID");
        }
    }

    public enum OutcomeEnum {
        PASSED("PASSED"),
        FAILED("FAILED");

        private final String code;

        OutcomeEnum(String code) {
            this.code = code;
        }

        @JsonValue
        public String getCode() {
            return code;
        }

        @JsonCreator
        public static OutcomeEnum fromCode(String code) {
            for (var value : values()) {
                if (value.code.equals(code)) return value;
            }
            throw new IllegalArgumentException("TENANT_INGRESS_ROUTE_OUTCOME_INVALID");
        }
    }

    public enum ProbeKindEnum {
        APP_DNS("APP_DNS"),
        APP_TLS("APP_TLS"),
        AUTH_DNS("AUTH_DNS"),
        AUTH_TLS("AUTH_TLS"),
        CONFIG("CONFIG"),
        OIDC_DISCOVERY("OIDC_DISCOVERY"),
        OIDC_JWKS("OIDC_JWKS"),
        DISABLED_APP("DISABLED_APP"),
        DISABLED_HOST("DISABLED_HOST"),
        DISABLED_AUTH("DISABLED_AUTH");

        private final String code;

        ProbeKindEnum(String code) {
            this.code = code;
        }

        @JsonValue
        public String getCode() {
            return code;
        }

        @JsonCreator
        public static ProbeKindEnum fromCode(String code) {
            for (var value : values()) {
                if (value.code.equals(code)) return value;
            }
            throw new IllegalArgumentException("TENANT_INGRESS_PROBE_KIND_INVALID");
        }
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ResolveResult(@JsonFormat(shape = JsonFormat.Shape.STRING) Instant issuedAt, String environment, String changeId, String revision,
                                Integer attempt, String state, String requestDigest, List<CurrentTargetResult> targets) {
        public ResolveResult { targets = List.copyOf(targets); }
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record CurrentTargetResult(String code, String host, String authHost, boolean enabled, String fence,
                                      List<String> applications, SnapshotResult snapshot, List<PriorRevisionResult> prior) {
        public CurrentTargetResult {
            applications = List.copyOf(applications);
            prior = List.copyOf(prior);
        }
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record SnapshotResult(String revision, String digest, String state, JsonNode material) {
        public SnapshotResult { material = material.deepCopy(); }
        @Override public JsonNode material() { return material.deepCopy(); }
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record PriorRevisionResult(String revision, String fence, String digest, String state,
                                      @JsonFormat(shape = JsonFormat.Shape.STRING) Instant drainObservedAt, @JsonFormat(shape = JsonFormat.Shape.STRING) Instant drainNotBefore) { }

    public record ReportCommand(@NotBlank @Pattern(regexp = REPORT) String reportId,
                                @NotBlank @Size(max = 64) String changeId,
                                @NotBlank @Pattern(regexp = ID) String revision,
                                @NotNull @Positive Integer attempt,
                                @NotNull @JsonFormat(shape = JsonFormat.Shape.STRING) Instant observedAt,
                                @NotNull ActionEnum action,
                                @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid TargetReportDTO> targets,
                                @Valid HistoryDTO history) {
        public ReportCommand { targets = freeze(targets); }
    }

    public record TargetReportDTO(@NotBlank @Pattern(regexp = CODE) String code,
                                  @NotBlank @Size(max = 64) String host,
                                  @NotBlank @Pattern(regexp = ID) String fence,
                                  @Pattern(regexp = DIGEST) String digest,
                                  OutcomeEnum outcome,
                                  @Pattern(regexp = "[A-Z][A-Z0-9_]{1,63}") String reasonCode,
                                  @NotNull @Size(max = 6) List<@NotNull @Valid RouteEvidenceDTO> routes,
                                  @NotNull @Size(max = 5) List<@NotNull @Valid ServiceEvidenceDTO> services,
                                  @NotNull @Size(max = 16) List<@NotNull @Valid ProbeEvidenceDTO> probes) {
        public TargetReportDTO {
            routes = freeze(routes);
            services = freeze(services);
            probes = freeze(probes);
        }
    }

    public record RouteEvidenceDTO(@NotBlank @Size(max = 63) String name,
                                   @NotNull Boolean present,
                                   @Size(max = 128) String uid,
                                   @Pattern(regexp = ID) String revision,
                                   @Pattern(regexp = ID) String fence,
                                   @Pattern(regexp = DIGEST) String digest,
                                   @Size(max = 128) String resourceVersion,
                                   @Positive Long generation,
                                   @Positive Long observedGeneration) {
        @JsonIgnore public boolean hasCompleteIdentity() {
            return uid != null && !uid.isBlank() && revision != null && fence != null && digest != null
                    && resourceVersion != null && !resourceVersion.isBlank() && generation != null && observedGeneration != null;
        }
        @JsonIgnore public boolean hasNoIdentity() {
            return uid == null && revision == null && fence == null && digest == null && resourceVersion == null
                    && generation == null && observedGeneration == null;
        }
    }

    public record ServiceEvidenceDTO(@NotBlank @Size(max = 63) String service,
                                     @NotBlank @Size(max = 128) String serviceUid,
                                     @NotBlank @Size(max = 128) String resourceVersion,
                                     @NotBlank @Pattern(regexp = DIGEST) String endpointSetDigest,
                                     @NotNull @Size(max = 128) List<@NotBlank @Pattern(regexp = INSTANCE) String> readyInstanceIds,
                                     @NotNull @Size(max = 128) List<@NotNull @Valid InstanceAckDTO> acks) {
        public ServiceEvidenceDTO {
            readyInstanceIds = freeze(readyInstanceIds);
            acks = freeze(acks);
        }
    }

    public record InstanceAckDTO(@NotBlank @Pattern(regexp = NONCE) String nonce,
                                 @NotBlank @Pattern(regexp = INSTANCE) String instanceId,
                                 @NotBlank @Size(max = 32) String receiver,
                                 @NotBlank @Size(max = 64) String host,
                                 @NotBlank @Pattern(regexp = ID) String revision,
                                 @NotBlank @Pattern(regexp = DIGEST) String digest,
                                 @NotBlank @Pattern(regexp = ID) String fence,
                                 @NotNull @Min(1) @Max(15000) Long remainingMillis,
                                 @NotNull @JsonFormat(shape = JsonFormat.Shape.STRING) Instant observedAt) { }

    public record ProbeEvidenceDTO(@NotNull ProbeKindEnum kind,
                                    @NotBlank @Size(max = 69) String host,
                                    @Size(max = 32) String app,
                                    @NotBlank @Pattern(regexp = ID) String revision,
                                    @Pattern(regexp = DIGEST) String digest,
                                    @NotBlank @Pattern(regexp = NONCE) String nonce,
                                    @NotNull @JsonFormat(shape = JsonFormat.Shape.STRING) Instant observedAt,
                                    @NotNull OutcomeEnum outcome,
                                    @NotNull @Min(0) @Max(599) Integer statusCode,
                                    @Pattern(regexp = DIGEST) String proofDigest) { }

    public record HistoryDTO(@NotBlank @Pattern(regexp = CODE) String code,
                             @NotBlank @Size(max = 64) String host,
                             @NotBlank @Pattern(regexp = ID) String revision,
                             @NotBlank @Pattern(regexp = ID) String fence,
                             @NotBlank @Pattern(regexp = DIGEST) String digest) { }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ReportResult(String reportId, String state, @JsonFormat(shape = JsonFormat.Shape.STRING) Instant drainNotBefore) { }

    private static <T> List<T> freeze(List<T> items) {
        return items == null ? null : List.copyOf(items);
    }
}
