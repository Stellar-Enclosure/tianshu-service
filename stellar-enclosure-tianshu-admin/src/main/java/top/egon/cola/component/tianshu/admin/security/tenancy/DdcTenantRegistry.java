package top.egon.cola.component.tianshu.admin.security.tenancy;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component("ddcTenantRegistry")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantRegistry {

    @Qualifier("egon.cola.component.tianshu.admin.tenancy-top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantAdminProperties")
    private final DdcTenantAdminProperties tenantProperties;

    private Map<String, TenantBinding> bindingsByIdentity = Map.of();
    private Map<Long, TenantBinding> bindingsById = Map.of();

    @PostConstruct
    public void initialize() {
        List<DdcTenantBindingDTO> configuredBindings = requiredList(
                tenantProperties.getBindings(), "bindings");
        LinkedHashMap<String, TenantBinding> identityMap = new LinkedHashMap<>();
        LinkedHashMap<Long, TenantBinding> idMap = new LinkedHashMap<>();
        for (DdcTenantBindingDTO value : configuredBindings) {
            if (value == null || value.getTenantId() == null || value.getTenantId() <= 0
                    || value.getIdentityTenantId() == null
                    || value.getIdentityTenantId().isBlank()
                    || "*".equals(value.getIdentityTenantId().trim())) {
                throw new IllegalStateException("Invalid Tianshu tenant binding");
            }
            TenantBinding binding = new TenantBinding(
                    value.getTenantId(), value.getIdentityTenantId().trim(), value.isEnabled());
            if (identityMap.putIfAbsent(binding.identityTenantId(), binding) != null
                    || idMap.putIfAbsent(binding.tenantId(), binding) != null) {
                throw new IllegalStateException("Duplicate Tianshu tenant binding");
            }
        }
        bindingsByIdentity = Map.copyOf(identityMap);
        bindingsById = Map.copyOf(idMap);
        log.info("Initialized Tianshu tenant bindings: tenants={}", bindingsById.size());
    }

    public DdcTenantBindingDTO requireByIdentityTenantId(String identityTenantId) {
        if (identityTenantId == null || identityTenantId.isBlank()) {
            throw new IllegalArgumentException("TENANT_IDENTITY_UNREGISTERED");
        }
        String trimmed = identityTenantId.trim();
        TenantBinding binding = bindingsByIdentity.get(trimmed);
        if (binding != null) {
            if (!binding.enabled()) {
                throw new IllegalArgumentException("TENANT_IDENTITY_UNREGISTERED");
            }
            return bindingDTO(binding);
        }
        long parsed = parsePositiveTenantId(trimmed);
        return DdcTenantBindingDTO.builder()
                .tenantId(parsed)
                .identityTenantId(trimmed)
                .enabled(true)
                .build();
    }

    public DdcTenantBindingDTO requireEnabledTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0) {
            throw new IllegalArgumentException("TENANT_ID_UNREGISTERED");
        }
        TenantBinding binding = bindingsById.get(tenantId);
        if (binding != null) {
            if (!binding.enabled()) {
                throw new IllegalArgumentException("TENANT_ID_UNREGISTERED");
            }
            return bindingDTO(binding);
        }
        return DdcTenantBindingDTO.builder()
                .tenantId(tenantId)
                .identityTenantId(Long.toString(tenantId))
                .enabled(true)
                .build();
    }

    private static long parsePositiveTenantId(String value) {
        if (!value.matches("[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException("TENANT_IDENTITY_UNREGISTERED");
        }
        try {
            long parsed = Long.parseLong(value);
            if (parsed <= 0) {
                throw new IllegalArgumentException("TENANT_IDENTITY_UNREGISTERED");
            }
            return parsed;
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("TENANT_IDENTITY_UNREGISTERED", invalid);
        }
    }

    public DdcTenantContextDTO resolveUserContext(String identityTenantId, String subject) {
        DdcTenantBindingDTO binding = requireByIdentityTenantId(identityTenantId);
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("TENANT_ACTOR_REQUIRED");
        }
        return new DdcTenantContextDTO(
                binding.getTenantId(), binding.getIdentityTenantId(), "user:" + subject.trim());
    }

    private static <T> List<T> requiredList(
            List<T> values,
            String name) {
        if (values == null) {
            throw new IllegalStateException("Tianshu tenant " + name + " must not be null");
        }
        return List.copyOf(values);
    }

    private static DdcTenantBindingDTO bindingDTO(TenantBinding binding) {
        return DdcTenantBindingDTO.builder()
                .tenantId(binding.tenantId())
                .identityTenantId(binding.identityTenantId())
                .enabled(binding.enabled())
                .build();
    }

    private record TenantBinding(long tenantId, String identityTenantId, boolean enabled) {
    }
}
