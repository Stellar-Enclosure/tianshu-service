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
                || !"LOCAL".equals(properties.getTransactionDefaultType()) || properties.getDataSources().size() != 1) {
            throw new IllegalStateException("TIANSHU_TENANT_INGRESS_SINGLE_PRIMARY_REQUIRED");
        }
        var primary = properties.getDataSources().getFirst();
        if (primary.role() != EgonColaShardingProperties.DataSourceRoleEnum.PRIMARY
                || !primary.name().equals(primary.logicalName()) || !"org.postgresql.Driver".equals(primary.driverClassName())) {
            throw new IllegalStateException("TIANSHU_TENANT_INGRESS_SINGLE_PRIMARY_REQUIRED");
        }
        for (String logicalTable : TABLES) {
            var profile = profiles.get(logicalTable);
            var expected = Map.of(new PartitionKeyBO(0, 0),
                    List.of(new EgonColaPhysicalTargetBO(primary.logicalName(), "public", logicalTable + "_t0")));
            if (profile == null || profile.kind() != TableKindEnum.TENANT_LEGACY || profile.tenantSlotCount() != 1
                    || profile.secondaryBucketCount() != 1 || !expected.equals(profile.actualNodes())) {
                throw new IllegalStateException("TIANSHU_TENANT_INGRESS_ROUTE_MISMATCH: " + logicalTable);
            }
        }
    }
}
