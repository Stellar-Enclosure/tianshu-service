package top.egon.cola.component.tianshu.admin.service.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.component.tianshu.admin.config.DdcTenantIngressProperties;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.KnownRevisionBO;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressSnapshotRepository;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantRegistry;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressFormats;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressMaterialCodec;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotStateEnum;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressSnapshotVO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotKnownDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseEntryDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseRequestDTO;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.dto.TenantIngressSnapshotLeaseResponseDTO;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service("ddcTenantIngressLeaseService")
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressLeaseService {
    static final int MAX_ENTRIES = 1_000;
    private static final Duration LEASE_DURATION = Duration.ofSeconds(15);

    @Qualifier("ddcTenantIngressSnapshotRepository") private final DdcTenantIngressSnapshotRepository repository;
    @Qualifier("ddcTenantRegistry") private final DdcTenantRegistry registry;
    @Qualifier("ddcTenantContextExecutor") private final DdcTenantContextExecutor contexts;
    @Qualifier("ddcTenantIngressTransactionTemplate") private final TransactionTemplate transaction;
    @Qualifier("ddcTenantIngressClock") private final Clock clock;
    @Qualifier("jacksonObjectMapper") private final ObjectMapper mapper;
    @Qualifier("tenantIngressMaterialCodec") private final TenantIngressMaterialCodec codec;
    private final DdcTenantIngressProperties properties;

    public TenantIngressSnapshotLeaseResponseDTO resolve(TenantIngressSnapshotLeaseRequestDTO request, Set<String> allowedApps) {
        Map<KnownRevisionBO, TenantIngressSnapshotKnownDTO> known = knownEntries(request);
        Instant issuedAt = clock.instant();
        List<DdcTenantIngressLeaseRowBO> rows = authorityBatch(allowedApps, List.copyOf(known.keySet()));
        if (rows == null || rows.size() > MAX_ENTRIES + known.size()) throw new Rejected(ReasonEnum.UNAVAILABLE);

        List<TenantIngressSnapshotLeaseEntryDTO> entries = new ArrayList<>();
        List<TenantIngressSnapshotLeaseEntryDTO> retiredKnown = new ArrayList<>();
        Set<KnownRevisionBO> inScope = new HashSet<>();
        for (DdcTenantIngressLeaseRowBO row : rows) {
            var material = readMaterial(row);
            if (Collections.disjoint(material.snapshot().apps().keySet(), allowedApps)) continue;
            KnownRevisionBO key = row.key();
            if (!inScope.add(key)) throw new Rejected(ReasonEnum.UNAVAILABLE);

            var previous = known.get(key);
            if (previous != null && Long.parseLong(previous.fence()) > row.fence()) {
                throw new Rejected(ReasonEnum.UNAVAILABLE);
            }
            if (row.retired()) {
                if (previous == null || !row.digest().equals(previous.digest())) throw new Rejected(ReasonEnum.SCOPE_DENIED);
                retiredKnown.add(new TenantIngressSnapshotLeaseEntryDTO(row.host(), Long.toString(row.revision()),
                        row.digest(), Long.toString(row.fence()), TenantIngressSnapshotStateEnum.REVOKED, null));
            } else {
                entries.add(new TenantIngressSnapshotLeaseEntryDTO(row.host(), Long.toString(row.revision()), row.digest(),
                        Long.toString(row.fence()), state(row),
                        previous != null && row.digest().equals(previous.digest()) ? null : material.json()));
            }
        }
        if (entries.size() > MAX_ENTRIES) throw new Rejected(ReasonEnum.UNAVAILABLE);
        if (!inScope.containsAll(known.keySet())) throw new Rejected(ReasonEnum.SCOPE_DENIED);
        // The complete live batch has priority. An authenticated, scoped retired known key omitted here
        // has no renewal in the replacement view, while unknown/unscoped keys still fail above.
        entries.addAll(retiredKnown.subList(0, Math.min(MAX_ENTRIES - entries.size(), retiredKnown.size())));
        if (!clock.instant().isBefore(issuedAt.plus(LEASE_DURATION))) throw new Rejected(ReasonEnum.UNAVAILABLE);
        return new TenantIngressSnapshotLeaseResponseDTO(issuedAt, issuedAt.plus(LEASE_DURATION), entries);
    }

    private List<DdcTenantIngressLeaseRowBO> authorityBatch(Set<String> allowedApps, List<KnownRevisionBO> known) {
        try {
            var mapped = registry.requireByIdentityTenantId(properties.controlOwnerIdentityTenantId().toString());
            var owner = new DdcTenantContextDTO(mapped.getTenantId(), mapped.getIdentityTenantId(), "service:tenant-ingress");
            return contexts.call(owner, () -> transaction.execute(
                    status -> repository.readPrimaryBatch(properties.environment(), allowedApps, known, MAX_ENTRIES + known.size() + 1)));
        } catch (RuntimeException failure) {
            log.debug("Tenant ingress authority read failed: {}", failure.getClass().getSimpleName());
            throw new Rejected(ReasonEnum.UNAVAILABLE);
        }
    }

    private MaterialBO readMaterial(DdcTenantIngressLeaseRowBO row) {
        try {
            JsonNode material = mapper.reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(row.material());
            var snapshot = codec.decode(material);
            if (!row.host().equals(snapshot.host()) || !Long.toString(row.identityTenantId()).equals(snapshot.identityTenantId())
                    || !Long.toString(row.revision()).equals(snapshot.revision()) || row.revisionFence() > row.fence()
                    || !row.material().equals(new String(codec.canonicalBytes(material), StandardCharsets.UTF_8))
                    || !row.digest().equals(codec.digest(material))) {
                throw new Rejected(ReasonEnum.UNAVAILABLE);
            }
            return new MaterialBO(material, snapshot);
        } catch (JsonProcessingException | IllegalArgumentException invalid) {
            throw new Rejected(ReasonEnum.UNAVAILABLE);
        }
    }

    private record MaterialBO(JsonNode json, TenantIngressSnapshotVO snapshot) {
    }

    private static TenantIngressSnapshotStateEnum state(DdcTenantIngressLeaseRowBO row) {
        if (row.revoked() || row.revisionFence() != row.fence()) return TenantIngressSnapshotStateEnum.REVOKED;
        return switch (row.state()) {
            case "PREPARED" -> TenantIngressSnapshotStateEnum.PREPARED;
            case "SERVING" -> TenantIngressSnapshotStateEnum.SERVING;
            case "REVOKED" -> TenantIngressSnapshotStateEnum.REVOKED;
            default -> throw new Rejected(ReasonEnum.UNAVAILABLE);
        };
    }

    private static Map<KnownRevisionBO, TenantIngressSnapshotKnownDTO> knownEntries(TenantIngressSnapshotLeaseRequestDTO request) {
        Map<KnownRevisionBO, TenantIngressSnapshotKnownDTO> known = new HashMap<>();
        try {
            for (TenantIngressSnapshotKnownDTO item : request.known()) {
                if (!TenantIngressFormats.appHost(item.host())) throw new Rejected(ReasonEnum.INVALID_REQUEST);
                var key = new KnownRevisionBO(item.host(), TenantIngressFormats.positiveLong(item.revision()));
                TenantIngressFormats.positiveLong(item.fence());
                if (known.putIfAbsent(key, item) != null) throw new Rejected(ReasonEnum.INVALID_REQUEST);
            }
        } catch (IllegalArgumentException invalid) {
            throw new Rejected(ReasonEnum.INVALID_REQUEST);
        }
        return known;
    }

    public enum ReasonEnum { INVALID_REQUEST, SCOPE_DENIED, UNAVAILABLE }

    public static final class Rejected extends RuntimeException {
        private final ReasonEnum reason;

        Rejected(ReasonEnum reason) {
            super(reason.name());
            this.reason = reason;
        }

        public ReasonEnum reason() {
            return reason;
        }
    }
}
