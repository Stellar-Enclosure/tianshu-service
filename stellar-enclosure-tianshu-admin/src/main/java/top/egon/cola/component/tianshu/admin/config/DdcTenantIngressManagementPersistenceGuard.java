package top.egon.cola.component.tianshu.admin.config;

import top.egon.cola.component.common.mybatis.ddl.EgonColaDdlManifestBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaPhysicalTargetBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO.PartitionKeyBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO.TableKindEnum;
import top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Checks the permanent Phase 3 relations before their single-primary transaction can be used. */
public final class DdcTenantIngressManagementPersistenceGuard {
    public static final String SCHEMA_VERSION = "20261202_002";
    public static final List<String> TABLES = List.of("ddc_tenant_ingress_intent", "ddc_tenant_ingress_desired",
            "ddc_tenant_ingress_step");
    private static final Set<String> COMMON_COLUMNS = Set.of("id", "tenant_id", "create_user_id", "create_time",
            "update_user_id", "update_time", "deleted_at", "version");
    private static final Map<String, Set<String>> COLUMNS = Map.of(
            "ddc_tenant_ingress_intent", Set.of("environment", "code", "host", "auth_host", "mode",
                    "requested_adopt_id", "initial_admin_subject", "identity_tenant_id", "origin_change_id",
                    "origin_revision", "origin_definition", "origin_digest", "fence", "revoked"),
            "ddc_tenant_ingress_desired", Set.of("config_item_id", "revision", "change_id", "material", "digest",
                    "state", "attempt"),
            "ddc_tenant_ingress_step", Set.of("change_id", "code", "step", "request_digest", "state", "result",
                    "error_code"));
    private static final Map<String, Set<String>> CONSTRAINTS = Map.of(
            "ddc_tenant_ingress_intent", Set.of("uk_ingress_intent_code", "uk_ingress_intent_host",
                    "uk_ingress_intent_auth_host", "fk_ingress_intent_origin", "ck_ingress_intent_origin_digest",
                    "ck_ingress_intent_mode"),
            "ddc_tenant_ingress_desired", Set.of("uk_ingress_desired_revision", "uk_ingress_desired_change",
                    "fk_ingress_desired_config_revision", "ck_ingress_desired_digest"),
            "ddc_tenant_ingress_step", Set.of("uk_ingress_step_key", "fk_ingress_step_desired", "ck_ingress_step_outcome"));

    private DdcTenantIngressManagementPersistenceGuard() {
    }

    public static boolean includes(EgonColaDdlManifestBO manifest) {
        return manifest.scripts().stream().anyMatch(script -> SCHEMA_VERSION.equals(script.version()));
    }

    public static void requireRoutes(EgonColaShardingProperties sharding, Map<String, EgonColaRoutingProfileBO> profiles) {
        DdcTenantIngressPersistenceGuard.requireRoutes(sharding, profiles);
        boolean singleSlot = sharding.getDataSources().size() == 1
                && profiles.values().stream().allMatch(p -> p.actualNodes().values().stream().allMatch(n -> n.size() <= 1));
        if (singleSlot) {
            var primary = sharding.getDataSources().getFirst();
            for (String table : TABLES) {
                var route = sharding.getTables().get(table);
                var profile = profiles.get(table);
                var expected = Map.of(new PartitionKeyBO(0, 0),
                        List.of(new EgonColaPhysicalTargetBO(primary.logicalName(), "public", table + "_t0")));
                if (route == null || !"STANDARD_TENANT_ID".equals(route.type())
                        || profile == null || profile.kind() != TableKindEnum.TENANT_LEGACY || profile.tenantSlotCount() != 1
                        || profile.secondaryBucketCount() != 1 || !expected.equals(profile.actualNodes())) {
                    throw new IllegalStateException("TIANSHU_TENANT_INGRESS_MANAGEMENT_ROUTE_MISMATCH: " + table);
                }
            }
            return;
        }
        java.util.Set<String> declaredPrimaries = new java.util.LinkedHashSet<>();
        sharding.getDataSources().forEach(ds -> declaredPrimaries.add(ds.logicalName()));
        for (String table : TABLES) {
            var route = sharding.getTables().get(table);
            if (route == null || !"STANDARD_TENANT_ID".equals(route.type())) {
                throw new IllegalStateException("TIANSHU_TENANT_INGRESS_MANAGEMENT_ROUTE_MISMATCH: " + table);
            }
            DdcTenantIngressPersistenceGuard.requireTenantShardedTable(
                    profiles, table, declaredPrimaries, "TIANSHU_TENANT_INGRESS_MANAGEMENT_ROUTE_MISMATCH: ");
        }
    }

    static void validateSchema(DatabaseMetaData metadata, Connection connection) throws SQLException {
        validateSchema(metadata, connection, false);
    }

    static void validateSchema(DatabaseMetaData metadata, Connection connection, boolean multishard) throws SQLException {
        for (String table : TABLES) {
            String physical = table + "_t0";
            var expected = new HashSet<>(COMMON_COLUMNS);
            if (multishard) {
                expected.add("org_id");
                expected.add("dept_id");
            }
            expected.addAll(COLUMNS.get(table));
            var columns = new HashSet<String>();
            try (var rows = metadata.getColumns(null, "public", physical, null)) {
                while (rows.next()) columns.add(rows.getString("COLUMN_NAME"));
            }
            var constraints = new HashSet<String>();
            try (var statement = connection.prepareStatement("""
                    SELECT conname FROM pg_constraint WHERE conrelid = to_regclass(?) AND convalidated
                    """)) {
                statement.setString(1, "public." + physical);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) constraints.add(rows.getString(1));
                }
            }
            if (!columns.equals(expected) || !constraints.containsAll(CONSTRAINTS.get(table))) {
                throw new IllegalStateException("TIANSHU_TENANT_INGRESS_MANAGEMENT_SCHEMA_MISMATCH: " + physical);
            }
            try (var statement = connection.prepareStatement("""
                    SELECT 1 FROM pg_trigger t JOIN pg_proc p ON p.oid = t.tgfoid
                    JOIN pg_namespace n ON n.oid = p.pronamespace
                    WHERE t.tgrelid = to_regclass(?) AND t.tgname = ?
                      AND t.tgtype = 31 AND t.tgenabled IN ('O', 'A') AND NOT t.tgisinternal
                      AND p.proname = ? AND n.nspname = 'public'
                    """)) {
                statement.setString(1, "public." + physical);
                statement.setString(2, table + "_immutable");
                statement.setString(3, table + "_guard");
                try (var rows = statement.executeQuery()) {
                    if (!rows.next()) {
                        throw new IllegalStateException("TIANSHU_TENANT_INGRESS_MANAGEMENT_GUARD_MISSING: " + physical);
                    }
                }
            }
        }
    }
}
