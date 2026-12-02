package top.egon.cola.component.tianshu.admin.model.bo;

import java.util.List;
import java.util.Set;
import top.egon.cola.platform.tianquan.shoubing.starter.ingress.TenantIngressFormats;

/** The current or original immutable work order sent to the provisioning owners. */
public record DdcTenantIngressProvisionCommandBO(
        String changeId, String originChangeId, String bindingCode, String desiredRevision,
        String requestDigest, String environment, String mode, String name, String host, String authHost,
        String initialAdminSubject, String identityTenantId, List<String> applications) {
    private static final Set<String> APPLICATIONS = Set.of("portal", "tianquan-jianshen", "tianshu", "yuheng");

    public DdcTenantIngressProvisionCommandBO {
        applications = List.copyOf(applications);
        if (!changeId(changeId) || !changeId(originChangeId) || !decimal(desiredRevision)
                || !matches(bindingCode, "(?=.{3,32}$)(?!auth-)[a-z][a-z0-9]*(?:-[a-z0-9]+)*")
                || !matches(requestDigest, "[0-9a-f]{64}") || !matches(environment, "[a-z][a-z0-9-]{0,31}")
                || name == null || name.isBlank() || name.codePointCount(0, name.length()) > 200 || !name.equals(name.strip())
                || name.chars().anyMatch(Character::isISOControl)
                || !TenantIngressFormats.appHost(host) || !host.startsWith(bindingCode + ".")
                || !("auth-" + host).equals(authHost)
                || !validProvisioning(mode, initialAdminSubject, identityTenantId)
                || !applications.contains("portal") || !APPLICATIONS.containsAll(applications)
                || !applications.equals(applications.stream().distinct().sorted().toList())) {
            throw new IllegalArgumentException("Invalid tenant ingress owner command");
        }
    }

    private static boolean validProvisioning(String mode, String subject, String tenantId) {
        if ("create".equals(mode)) return tenantId == null && matches(subject, "[A-Za-z0-9._:@-]{1,64}");
        return "adopt".equals(mode) && subject == null && decimal(tenantId);
    }

    private static boolean changeId(String value) {
        return decimal(value) || matches(value, "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    }

    private static boolean decimal(String value) {
        return matches(value, "[1-9][0-9]{0,18}")
                && (value.length() < 19 || value.compareTo(Long.toString(Long.MAX_VALUE)) <= 0);
    }

    private static boolean matches(String value, String pattern) {
        return value != null && value.matches(pattern);
    }
}
