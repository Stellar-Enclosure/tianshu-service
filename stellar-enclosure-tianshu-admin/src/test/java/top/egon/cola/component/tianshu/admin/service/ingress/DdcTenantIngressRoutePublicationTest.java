package top.egon.cola.component.tianshu.admin.service.ingress;

import org.junit.jupiter.api.Test;
import top.egon.cola.component.tianshu.admin.common.DdcTenantIngressException;
import top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.*;
import top.egon.cola.component.tianshu.admin.service.ingress.DdcTenantIngressGateEvidenceValidator.GateTargetBO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotVO;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.CODEC;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.HOST;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.NOW;
import static top.egon.cola.component.tianshu.admin.config.DdcTenantIngressTestFixture.material;
import static top.egon.cola.component.tianshu.admin.model.dto.DdcTenantIngressRoutePublicationDTO.ProbeKindEnum.*;

public class DdcTenantIngressRoutePublicationTest {
    private static final Map<String, String> PATHS = Map.of(
            "portal", "portal", "tianquan-jianshen", "jianshen", "yuheng", "yuheng", "tianshu", "tianshu");
    private static final Map<String, String> RECEIVERS = Map.of(
            "tianshu-admin-tenant-entry", "TIANSHU", "tianquan-jianshen-tenant-entry", "JIANSHEN",
            "tianquan-shoubing-tenant-entry", "SHOUBING", "yaoguang-tenant-entry", "YAOGUANG",
            "yuheng-admin-tenant-entry", "YUHENG");
    private static final String DIGEST = "a".repeat(64);
    private final DdcTenantIngressGateEvidenceValidator validator = new DdcTenantIngressGateEvidenceValidator();

    @Test
    void gatesSuccessOnEveryReadyInstanceCurrentRouteAndExactConfigBytes() {
        var snapshot = CODEC.decode(material(1));
        var target = new GateTargetBO("alpha", HOST, snapshot.authHost(), true, "1", "1", DIGEST, Set.of("portal"), snapshot);
        var proof = passing(target.code(), target.host(), target.authHost(), target.revision(), target.fence(),
                target.digest(), target.applications(), snapshot, NOW);
        assertThatCode(() -> validator.requireFinalTarget(proof, target, NOW, NOW)).doesNotThrowAnyException();
        var missingAck = new ArrayList<>(proof.services());
        var first = missingAck.getFirst();
        missingAck.set(0, new ServiceEvidenceDTO(first.service(), first.serviceUid(), first.resourceVersion(),
                first.endpointSetDigest(), first.readyInstanceIds(), List.of()));
        var missingAckProof = new TargetReportDTO(proof.code(), proof.host(), proof.fence(), proof.digest(), proof.outcome(),
                null, proof.routes(), missingAck, proof.probes());
        assertThatThrownBy(() -> validator.requireFinalTarget(missingAckProof, target, NOW, NOW))
                .isInstanceOf(DdcTenantIngressException.class);
        assertThatThrownBy(() -> validator.requireFinalTarget(proof, target, NOW, NOW.plusSeconds(15)))
                .isInstanceOf(DdcTenantIngressException.class);
        var wrongBytes = proof.probes().stream().map(probe -> probe.kind() == CONFIG
                ? new ProbeEvidenceDTO(probe.kind(), probe.host(), probe.app(), probe.revision(), probe.digest(), probe.nonce(),
                        probe.observedAt(), probe.outcome(), probe.statusCode(), DIGEST) : probe).toList();
        var wrongBytesProof = new TargetReportDTO(proof.code(), proof.host(), proof.fence(), proof.digest(),
                proof.outcome(), null, proof.routes(), proof.services(), wrongBytes);
        assertThatThrownBy(() -> validator.requireFinalTarget(wrongBytesProof, target, NOW, NOW))
                .isInstanceOf(DdcTenantIngressException.class);
        var wrongGeneration = proof.routes().stream().map(route -> Boolean.TRUE.equals(route.present())
                ? new RouteEvidenceDTO(route.name(), true, route.uid(), route.revision(), route.fence(), route.digest(),
                        route.resourceVersion(), 2L, 1L) : route).toList();
        var wrongRoutes = new TargetReportDTO(proof.code(), proof.host(), proof.fence(), proof.digest(),
                proof.outcome(), null, wrongGeneration, proof.services(), proof.probes());
        assertThatThrownBy(() -> validator.requireFinalTarget(wrongRoutes, target, NOW, NOW))
                .isInstanceOf(DdcTenantIngressException.class);
    }

    @Test
    void payloadProbesHaveTheirOwnBoundedWindowWhileAcknowledgementsStillRequireAValidLease() {
        var snapshot = CODEC.decode(material(1));
        var target = new GateTargetBO("alpha", HOST, snapshot.authHost(), true, "1", "1", DIGEST, Set.of("portal"), snapshot);
        var current = passing(target.code(), target.host(), target.authHost(), target.revision(), target.fence(),
                target.digest(), target.applications(), snapshot, NOW);
        var thirtySecondsEarlier = passing(target.code(), target.host(), target.authHost(), target.revision(), target.fence(),
                target.digest(), target.applications(), snapshot, NOW.minusSeconds(30));
        var sixtyOneSecondsEarlier = passing(target.code(), target.host(), target.authHost(), target.revision(), target.fence(),
                target.digest(), target.applications(), snapshot, NOW.minusSeconds(61));
        var freshEnoughProbes = new TargetReportDTO(current.code(), current.host(), current.fence(), current.digest(),
                current.outcome(), null, current.routes(), current.services(), thirtySecondsEarlier.probes());
        assertThatCode(() -> validator.requireFinalTarget(freshEnoughProbes, target, NOW, NOW)).doesNotThrowAnyException();
        var expiredProbes = new TargetReportDTO(current.code(), current.host(), current.fence(), current.digest(),
                current.outcome(), null, current.routes(), current.services(), sixtyOneSecondsEarlier.probes());
        assertThatThrownBy(() -> validator.requireFinalTarget(expiredProbes, target, NOW, NOW))
                .isInstanceOf(DdcTenantIngressException.class);
        assertThatThrownBy(() -> validator.requireFresh(NOW.minusSeconds(11), NOW))
                .isInstanceOf(DdcTenantIngressException.class);
    }

    public static TargetReportDTO passing(String code, String host, String authHost, String revision, String fence,
                                          String digest, Set<String> apps, TenantIngressSnapshotVO snapshot, Instant time) {
        boolean enabled = snapshot != null;
        var routePaths = new ArrayList<>(List.of("entry", "auth"));
        routePaths.addAll(PATHS.values());
        var routes = routePaths.stream().map(path -> {
            String name = code + "-" + path;
            boolean present = enabled && ("entry".equals(path) || "auth".equals(path)
                    || apps.stream().map(PATHS::get).anyMatch(path::equals));
            return new RouteEvidenceDTO(name, present, present ? name : null, present ? revision : null, present ? fence : null,
                    present ? digest : null, present ? "7" : null, present ? 1L : null, present ? 1L : null);
        }).toList();
        var services = new ArrayList<ServiceEvidenceDTO>();
        var probes = new ArrayList<ProbeEvidenceDTO>();
        if (enabled) {
            RECEIVERS.forEach((service, receiver) -> {
                if ("YUHENG".equals(receiver) && !apps.contains("yuheng")) return;
                var ids = IntStream.range(0, 2).mapToObj(index -> receiver + "-pod-" + index + ":" + UUID.randomUUID()).toList();
                var acks = ids.stream().map(id -> new InstanceAckDTO(nonce(), id, receiver, host, revision, digest,
                        fence, 15_000L, time)).toList();
                services.add(new ServiceEvidenceDTO(service, service + "-uid", "7", DIGEST, ids, acks));
            });
            for (var kind : List.of(APP_DNS, APP_TLS, AUTH_DNS, AUTH_TLS, OIDC_DISCOVERY, OIDC_JWKS)) {
                boolean auth = kind != APP_DNS && kind != APP_TLS;
                int status = kind == OIDC_DISCOVERY || kind == OIDC_JWKS ? 200 : 0;
                probes.add(probe(kind, auth ? authHost : host, null, revision, digest, time, status, DIGEST));
            }
            PATHS.keySet().forEach(app -> probes.add(apps.contains(app)
                    ? probe(CONFIG, host, app, revision, digest, time, 200,
                            DdcTenantIngressGateEvidenceValidator.configDigest(snapshot, app))
                    : probe(DISABLED_APP, host, app, revision, digest, time, 404, DIGEST)));
        } else {
            probes.add(probe(DISABLED_HOST, host, null, revision, null, time, 404, DIGEST));
            probes.add(probe(DISABLED_AUTH, authHost, null, revision, null, time, 404, DIGEST));
        }
        return new TargetReportDTO(code, host, fence, digest, OutcomeEnum.PASSED, null, routes, services, probes);
    }

    private static ProbeEvidenceDTO probe(ProbeKindEnum kind, String host, String app, String revision, String digest,
                                          Instant at, int status, String proofDigest) {
        return new ProbeEvidenceDTO(kind, host, app, revision, digest, nonce(), at, OutcomeEnum.PASSED, status, proofDigest);
    }

    private static String nonce() {
        return UUID.randomUUID().toString();
    }
}
