package top.egon.cola.component.tianshu.admin.config;

import top.egon.cola.component.common.mybatis.routing.EgonColaPhysicalTargetBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO.PartitionKeyBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO.TableKindEnum;
import top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties;

import java.util.List;
import java.util.Map;

/** The leased manifest and its mutable fence must always be read on one physical PostgreSQL PRIMARY. */
public final class DdcTenantIngressPersistenceGuard {
    public static final List<String> TABLES = List.of("ddc_tenant_ingress_binding", "ddc_tenant_ingress_snapshot");
    public static final String SCHEMA_VERSION = "20261202_001";

    private DdcTenantIngressPersistenceGuard() {
    }

    public static void requireRoutes(EgonColaShardingProperties properties, Map<String, EgonColaRoutingProfileBO> profiles) {
        if (!properties.isEnabled() || properties.getMode() != EgonColaShardingProperties.ModeEnum.SHARDING
                || properties.getConfigStyle() != EgonColaShardingProperties.ConfigStyleEnum.STRATEGY
                || !"LOCAL".equals(properties.getTransactionDefaultType()) || properties.getDataSources().isEmpty()) {
            throw new IllegalStateException("TIANSHU_TENANT_INGRESS_SINGLE_PRIMARY_REQUIRED");
        }
        java.util.Set<String> declaredPrimaries = new java.util.LinkedHashSet<>();
        for (var primary : properties.getDataSources()) {
            if (primary.role() != EgonColaShardingProperties.DataSourceRoleEnum.PRIMARY
                    || !primary.name().equals(primary.logicalName()) || !"org.postgresql.Driver".equals(primary.driverClassName())) {
                throw new IllegalStateException("TIANSHU_TENANT_INGRESS_SINGLE_PRIMARY_REQUIRED");
            }
            declaredPrimaries.add(primary.logicalName());
        }
        boolean singleSlot = properties.getDataSources().size() == 1
                && profiles.values().stream().allMatch(p -> p.actualNodes().values().stream().allMatch(n -> n.size() <= 1));
        if (singleSlot) {
            var primary = properties.getDataSources().getFirst();
            for (String logicalTable : TABLES) {
                var profile = profiles.get(logicalTable);
                var expected = Map.of(new PartitionKeyBO(0, 0),
                        List.of(new EgonColaPhysicalTargetBO(primary.logicalName(), "public", logicalTable + "_t0")));
                if (profile == null || profile.kind() != TableKindEnum.TENANT_LEGACY || profile.tenantSlotCount() != 1
                        || profile.secondaryBucketCount() != 1 || !expected.equals(profile.actualNodes())) {
                    throw new IllegalStateException("TIANSHU_TENANT_INGRESS_ROUTE_MISMATCH: " + logicalTable);
                }
            }
            return;
        }
        for (String logicalTable : TABLES) {
            requireTenantShardedTable(profiles, logicalTable, declaredPrimaries, "TIANSHU_TENANT_INGRESS_ROUTE_MISMATCH: ");
        }
    }

    static void requireTenantShardedTable(Map<String, EgonColaRoutingProfileBO> profiles,
                                          String logicalTable,
                                          java.util.Set<String> declaredPrimaries,
                                          String errorPrefix) {
        var profile = profiles.get(logicalTable);
        var targets = profile == null ? null : profile.actualNodes().get(new PartitionKeyBO(0, 0));
        if (profile == null
                || profile.kind() != TableKindEnum.TENANT_LEGACY
                || profile.tenantSlotCount() != 1
                || profile.secondaryBucketCount() != 1
                || profile.actualNodes().size() != 1
                || targets == null || targets.isEmpty()) {
            throw new IllegalStateException(errorPrefix + logicalTable);
        }
        for (int slot = 0; slot < targets.size(); slot++) {
            var target = targets.get(slot);
            if (!declaredPrimaries.contains(target.group())
                    || !"public".equals(target.schema())
                    || !(logicalTable + "_t" + slot).equals(target.table())) {
                throw new IllegalStateException(errorPrefix + logicalTable);
            }
        }
    }
}
