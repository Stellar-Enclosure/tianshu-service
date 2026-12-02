package top.egon.cola.component.tianshu.admin.service.ingress;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.OutcomeEnum;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ProbeEvidenceDTO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ProbeKindEnum;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.RouteEvidenceDTO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ServiceEvidenceDTO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.TargetReportDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotVO;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ProbeKindEnum.*;

/** Interprets independently observed evidence against the fixed publication profile. */
@Slf4j
@Component("ddcTenantIngressGateEvidenceValidator")
public class DdcTenantIngressGateEvidenceValidator {
    private static final Duration REPORT_FRESHNESS = Duration.ofSeconds(10);
    private static final Duration ACK_FRESHNESS = Duration.ofSeconds(15);
    private static final Duration PROBE_FRESHNESS = Duration.ofSeconds(60);
    private static final Duration FUTURE_TOLERANCE = Duration.ofSeconds(2);
    private static final Map<String, String> APP_PATHS = Map.of(
            "portal", "portal", "tianquan-jianshen", "jianshen", "yuheng", "yuheng", "tianshu", "tianshu");
    private static final String CONFIG_SERVICE = "tianshu-admin-tenant-entry";
    private static final String YUHENG_SERVICE = "yuheng-admin-tenant-entry";
    private static final Map<String, String> RECEIVERS = Map.of(CONFIG_SERVICE, "TIANSHU",
            "tianquan-jianshen-tenant-entry", "JIANSHEN", "tianquan-shoubing-tenant-entry", "SHOUBING",
            "yaoguang-tenant-entry", "YAOGUANG", YUHENG_SERVICE, "YUHENG");

    public void requireFresh(Instant observedAt, Instant reference) {
        requireFresh(observedAt, reference, REPORT_FRESHNESS);
    }

    private static void requireFresh(Instant observedAt, Instant reference, Duration freshness) {
        if (observedAt.isBefore(reference.minus(freshness)) || observedAt.isAfter(reference.plus(FUTURE_TOLERANCE))) {
            throw incomplete();
        }
    }

    public void requireTargetTuple(TargetReportDTO proof, String code, String host, String fence, String digest) {
        if (!code.equals(proof.code()) || !host.equals(proof.host()) || !fence.equals(proof.fence())
                || !Objects.equals(digest, proof.digest())) throw incomplete();
    }

    public void requireFinalTarget(TargetReportDTO proof, GateTargetBO target, Instant observedAt, Instant primaryTime) {
        requireTargetTuple(proof, target.code(), target.host(), target.fence(), target.digest());
        if (proof.outcome() == OutcomeEnum.FAILED) {
            if (proof.reasonCode() == null || !proof.reasonCode().startsWith("TENANT_INGRESS_")) throw incomplete();
            return;
        }
        if (proof.outcome() != OutcomeEnum.PASSED || proof.reasonCode() != null) throw incomplete();
        requireReadyRoutes(proof, target);
        requireAcknowledgements(proof, target, observedAt, primaryTime);
        requireProbes(proof, target, observedAt);
    }

    public void requireNoReference(TargetReportDTO proof, String code, String revision) {
        var routes = routes(proof, code);
        for (var route : routes.values()) {
            if (Boolean.TRUE.equals(route.present()) && revision.equals(route.revision())) throw incomplete();
        }
    }

    public void requireRouteInventory(TargetReportDTO proof, String code) {
        routes(proof, code);
    }

    private static Map<String, RouteEvidenceDTO> routes(TargetReportDTO proof, String code) {
        var allowedNames = new HashSet<String>();
        allowedNames.add(code + "-entry");
        allowedNames.add(code + "-auth");
        APP_PATHS.values().forEach(path -> allowedNames.add(code + "-" + path));
        var entries = new LinkedHashMap<String, RouteEvidenceDTO>();
        var uids = new HashSet<String>();
        for (var route : proof.routes()) {
            if (entries.putIfAbsent(route.name(), route) != null
                    || (Boolean.TRUE.equals(route.present()) ? !route.hasCompleteIdentity() || !uids.add(route.uid())
                                                           : !route.hasNoIdentity())) throw incomplete();
        }
        if (!entries.keySet().equals(allowedNames)) throw incomplete();
        return entries;
    }

    private static void requireReadyRoutes(TargetReportDTO proof, GateTargetBO target) {
        var required = new HashSet<String>();
        if (target.enabled()) {
            required.add(target.code() + "-entry");
            required.add(target.code() + "-auth");
            target.applications().forEach(app -> required.add(target.code() + "-" + APP_PATHS.get(app)));
        }
        for (var route : routes(proof, target.code()).values()) {
            if (Boolean.TRUE.equals(route.present()) != required.contains(route.name())
                    || Boolean.TRUE.equals(route.present()) && (!target.revision().equals(route.revision())
                    || !target.fence().equals(route.fence()) || !target.digest().equals(route.digest())
                    || !Objects.equals(route.generation(), route.observedGeneration()))) throw incomplete();
        }
    }

    private void requireAcknowledgements(TargetReportDTO proof, GateTargetBO target, Instant observedAt, Instant primaryTime) {
        var required = new HashSet<String>();
        if (target.enabled()) {
            required.addAll(RECEIVERS.keySet());
            if (!target.applications().contains("yuheng")) required.remove(YUHENG_SERVICE);
        }
        var seen = new HashSet<String>();
        var services = new HashSet<String>();
        for (ServiceEvidenceDTO service : proof.services()) {
            if (!required.contains(service.service()) || !seen.add(service.service()) || !services.add(service.serviceUid())) {
                throw incomplete();
            }
            var readyIds = new HashSet<>(service.readyInstanceIds());
            if (readyIds.isEmpty() || readyIds.size() != service.readyInstanceIds().size()) throw incomplete();
            var podUids = new HashSet<String>();
            var instanceIds = new HashSet<String>();
            var nonces = new HashSet<String>();
            for (var ack : service.acks()) {
                requireFresh(ack.observedAt(), observedAt, ACK_FRESHNESS);
                Instant earliestUse = primaryTime.isAfter(observedAt) ? primaryTime : observedAt;
                if (!ack.observedAt().plusMillis(ack.remainingMillis()).isAfter(earliestUse)
                        || !nonces.add(ack.nonce()) || !instanceIds.add(ack.instanceId())
                        || !podUids.add(ack.instanceId().substring(0, ack.instanceId().indexOf(':')))
                        || !RECEIVERS.get(service.service()).equals(ack.receiver())
                        || !target.host().equals(ack.host()) || !target.revision().equals(ack.revision())
                        || !target.fence().equals(ack.fence()) || !target.digest().equals(ack.digest())) throw incomplete();
            }
            if (!readyIds.equals(instanceIds)) throw incomplete();
        }
        if (!required.equals(seen)) throw incomplete();
    }

    private void requireProbes(TargetReportDTO proof, GateTargetBO target, Instant observedAt) {
        var required = new HashSet<ProbeKeyBO>();
        if (target.enabled()) {
            required.add(new ProbeKeyBO(APP_DNS, target.host(), null));
            required.add(new ProbeKeyBO(APP_TLS, target.host(), null));
            required.add(new ProbeKeyBO(AUTH_DNS, target.authHost(), null));
            required.add(new ProbeKeyBO(AUTH_TLS, target.authHost(), null));
            required.add(new ProbeKeyBO(OIDC_DISCOVERY, target.authHost(), null));
            required.add(new ProbeKeyBO(OIDC_JWKS, target.authHost(), null));
            for (String app : APP_PATHS.keySet()) {
                required.add(new ProbeKeyBO(target.applications().contains(app) ? CONFIG : DISABLED_APP, target.host(), app));
            }
        } else {
            required.add(new ProbeKeyBO(DISABLED_HOST, target.host(), null));
            required.add(new ProbeKeyBO(DISABLED_AUTH, target.authHost(), null));
        }
        var nonces = new HashSet<String>();
        for (ProbeEvidenceDTO probe : proof.probes()) {
            requireFresh(probe.observedAt(), observedAt, PROBE_FRESHNESS);
            var key = new ProbeKeyBO(probe.kind(), probe.host(), probe.app());
            if (!required.remove(key) || !nonces.add(probe.nonce()) || !target.revision().equals(probe.revision())
                    || !Objects.equals(target.digest(), probe.digest()) || probe.outcome() != OutcomeEnum.PASSED
                    || probe.statusCode() != expectedStatus(probe.kind()) || probe.proofDigest() == null) throw incomplete();
            if (probe.kind() == CONFIG && !configDigest(target.material(), probe.app()).equals(probe.proofDigest())) {
                throw incomplete();
            }
        }
        if (!required.isEmpty()) throw incomplete();
    }

    static String configDigest(TenantIngressSnapshotVO material, String app) {
        String json = material.configJson(app);
        if (json == null) throw incomplete();
        String body = "window.__STELLAR_CONFIG__ = Object.freeze(" + json + ");";
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static int expectedStatus(ProbeKindEnum kind) {
        return switch (kind) {
            case APP_DNS, APP_TLS, AUTH_DNS, AUTH_TLS -> 0;
            case CONFIG, OIDC_DISCOVERY, OIDC_JWKS -> 200;
            case DISABLED_APP, DISABLED_HOST, DISABLED_AUTH -> 404;
        };
    }

    private static DdcTenantIngressException incomplete() {
        return new DdcTenantIngressException(409, "TENANT_INGRESS_ROUTE_EVIDENCE_INVALID");
    }

    public record GateTargetBO(String code, String host, String authHost, boolean enabled, String revision, String fence,
                               String digest, Set<String> applications, TenantIngressSnapshotVO material) {
        public GateTargetBO { applications = Set.copyOf(applications); }
    }

    private record ProbeKeyBO(ProbeKindEnum kind, String host, String app) { }
}
