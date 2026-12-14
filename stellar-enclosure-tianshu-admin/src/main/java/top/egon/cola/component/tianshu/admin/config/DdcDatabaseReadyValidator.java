package top.egon.cola.component.tianshu.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.common.mybatis.ddl.EgonColaDdlManifestBO;
import top.egon.cola.component.common.mybatis.routing.EgonColaRoutingProfileBO;
import top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties;
import top.egon.cola.component.outbox.migration.OutboxManagedDdlInitializer;
import top.egon.cola.component.outbox.persistence.OutboxSchemaMetadataValidator;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** Fails application startup unless the managed Tianshu and Outbox schemas are already ready. */
@Slf4j
@Component("ddcDatabaseReadyValidator")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcDatabaseReadyValidator implements SmartInitializingSingleton {

    private static final String TIANSHU_MANIFEST = "db/egon-mp/repository-manifest.json";
    private static final List<String> TIANSHU_TABLES = List.of(
            "ddc_biz_t0", "ddc_env_t0", "ddc_app_t0", "ddc_namespace_t0", "ddc_namespace_env_app_t0",
            "ddc_config_item_t0", "ddc_config_version_t0", "ddc_publish_task_t0", "ddc_publish_ack_t0",
            "ddc_instance_t0", "ddc_operation_log_t0", "ddc_ai_resource_t0", "ddc_ai_version_t0",
            "ddc_ai_draft_node_t0", "ddc_ai_version_node_t0", "ddc_ai_publication_t0", "ddc_i18n_page_t0",
            "ddc_list_definition_t0", "ddc_list_template_t0", "ddc_list_template_column_t0", "ddc_list_selection_t0", "ddl_history");
    private static final Map<String, Set<String>> TABLE_COLUMNS = Map.ofEntries(
            Map.entry("ddc_list_definition_t0", Set.of("id", "tenant_id", "catalog_scope_id", "activation_version", "producer_id",
                    "producer_version", "artifact_digest", "page_resource_key", "list_key", "definition_digest", "definition_json", "created_at")),
            Map.entry("ddc_list_template_t0", Set.of("id", "tenant_id", "catalog_scope_id", "page_resource_key", "list_key", "template_type",
                    "owner_issuer", "owner_subject", "owner_digest", "template_name", "is_default", "version", "created_by", "created_at", "updated_by", "updated_at", "deleted_at")),
            Map.entry("ddc_list_template_column_t0", Set.of("tenant_id", "catalog_scope_id", "template_id", "column_key", "sort_order")),
            Map.entry("ddc_list_selection_t0", Set.of("id", "tenant_id", "catalog_scope_id", "page_resource_key", "list_key", "owner_issuer",
                    "owner_subject", "owner_digest", "template_id", "version", "updated_at")),
            Map.entry("ddc_i18n_page_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "biz_code", "namespace_id", "env_code", "app_code",
                    "page_code", "name", "default_locale", "draft_translations", "published_default_locale",
                    "published_translations", "published_version", "catalog_scope_id", "draft_activation_version",
                    "draft_source_hashes", "current_override_id", "published_source_hashes", "published_draft_revision",
                    "published_operation_id", "published_at")),
            Map.entry("ddc_biz_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "biz_code", "biz_name", "description",
                    "enabled", "created_at", "updated_at")),
            Map.entry("ddc_env_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "env_code", "description", "sort_order",
                    "enabled", "created_at", "updated_at")),
            Map.entry("ddc_app_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "app_code", "app_name", "owner",
                    "description", "enabled", "created_at", "updated_at", "biz_code")),
            Map.entry("ddc_namespace_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "namespace", "description", "enabled",
                    "created_at", "updated_at", "namespace_code", "biz_code")),
            Map.entry("ddc_namespace_env_app_t0", Set.of("id", "tenant_id", "create_user_id", "create_time",
                    "update_user_id", "update_time", "deleted_at", "version", "public_id", "namespace_id",
                    "env_code", "app_id", "enabled", "created_at", "updated_at")),
            Map.entry("ddc_config_item_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "app_code", "env", "namespace", "config_key",
                    "config_value", "default_value", "value_type", "current_version", "description", "enabled", "deleted",
                    "created_at", "updated_at", "published_version", "biz_code")),
            Map.entry("ddc_config_version_t0", Set.of("id", "tenant_id", "create_user_id", "create_time",
                    "update_user_id", "update_time", "deleted_at", "version", "public_id", "config_id", "app_code",
                    "env", "namespace", "config_key", "config_revision", "old_value", "new_value", "value_type",
                    "change_type", "change_reason", "operator", "operator_ip", "created_at", "biz_code")),
            Map.entry("ddc_publish_task_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "change_id", "config_id", "app_code", "env",
                    "namespace", "config_key", "target_version", "publish_mode", "status", "target_count", "ack_count",
                    "failed_count", "ignored_count", "timeout_count", "timeout_ms", "operator", "error_message",
                    "created_at", "updated_at", "content_checksum", "attempt_count", "dispatched_at", "completed_at",
                    "failure_stage", "biz_code")),
            Map.entry("ddc_publish_ack_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "change_id", "instance_id", "app_code", "env",
                    "namespace", "config_key", "target_version", "current_version", "ack_status", "error_message",
                    "ack_at", "lease_id", "content_checksum", "biz_code")),
            Map.entry("ddc_instance_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "public_id", "instance_id", "app_code", "env", "namespace",
                    "host", "port", "pid", "sdk_version", "status", "last_heartbeat_at", "created_at", "updated_at",
                    "lease_id", "lease_expire_at", "runtime_metadata", "biz_code", "resource_server_id", "resource_version",
                    "credential_id", "admission_expires_at")),
            Map.entry("ddc_operation_log_t0", Set.of("id", "tenant_id", "create_user_id", "create_time",
                    "update_user_id", "update_time", "deleted_at", "version", "public_id", "app_code", "env", "namespace",
                    "config_key", "operation_type", "operator", "operator_ip", "operation_content", "created_at", "biz_code")),
            Map.entry("ddc_ai_resource_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "biz_code", "namespace_id", "env_code", "app_code", "kind",
                    "resource_key", "display_name", "description", "draft_prompt", "last_version_no", "current_version_id")),
            Map.entry("ddc_ai_version_t0", Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                    "update_time", "deleted_at", "version", "resource_id", "version_no", "kind", "display_name",
                    "description", "prompt_text", "content_sha256", "content_bytes", "node_count", "source_version_id",
                    "change_note")),
            Map.entry("ddc_ai_draft_node_t0", Set.of("id", "tenant_id", "create_user_id", "create_time",
                    "update_user_id", "update_time", "deleted_at", "version", "resource_id", "parent_path", "path",
                    "node_type", "content", "content_sha256", "content_bytes")),
            Map.entry("ddc_ai_version_node_t0", Set.of("id", "tenant_id", "create_user_id", "create_time",
                    "update_user_id", "update_time", "deleted_at", "version", "version_id", "parent_path", "path",
                    "node_type", "content", "content_sha256", "content_bytes")),
            Map.entry("ddc_ai_publication_t0", Set.of("id", "tenant_id", "create_user_id", "create_time",
                    "update_user_id", "update_time", "deleted_at", "version", "resource_id", "operation", "request_id",
                    "request_sha256", "previous_version_id", "target_version_id", "source_version_id", "result_revision",
                    "target_created")),
            Map.entry("ddl_history", Set.of("tenant_id", "script", "type", "version", "checksum", "installed_on",
                    "execution_ms", "route_fingerprint")));
    private static final Map<String, IndexSpecBO> LIFECYCLE_INDEXES = Map.ofEntries(
            Map.entry("uk_i18n_page_lifecycle", new IndexSpecBO("ddc_i18n_page_t0",
                    List.of("tenant_id", "biz_code", "namespace_id", "env_code", "app_code", "page_code", "deleted_at"))),
            Map.entry("uk_i18n_page_live", new IndexSpecBO("ddc_i18n_page_t0",
                    List.of("tenant_id", "biz_code", "namespace_id", "env_code", "app_code", "page_code"))),
            Map.entry("uk_biz_lifecycle", new IndexSpecBO("ddc_biz_t0", List.of("tenant_id", "biz_code", "deleted_at"))),
            Map.entry("uk_biz_live", new IndexSpecBO("ddc_biz_t0", List.of("tenant_id", "biz_code"))),
            Map.entry("uk_env_lifecycle", new IndexSpecBO("ddc_env_t0", List.of("tenant_id", "env_code", "deleted_at"))),
            Map.entry("uk_env_live", new IndexSpecBO("ddc_env_t0", List.of("tenant_id", "env_code"))),
            Map.entry("uk_app_lifecycle", new IndexSpecBO("ddc_app_t0", List.of("tenant_id", "app_code", "deleted_at"))),
            Map.entry("uk_app_live", new IndexSpecBO("ddc_app_t0", List.of("tenant_id", "app_code"))),
            Map.entry("uk_namespace_lifecycle", new IndexSpecBO("ddc_namespace_t0",
                    List.of("tenant_id", "biz_code", "namespace_code", "deleted_at"))),
            Map.entry("uk_namespace_live", new IndexSpecBO("ddc_namespace_t0",
                    List.of("tenant_id", "biz_code", "namespace_code"))),
            Map.entry("uk_namespace_env_app_lifecycle", new IndexSpecBO("ddc_namespace_env_app_t0",
                    List.of("tenant_id", "namespace_id", "env_code", "app_id", "deleted_at"))),
            Map.entry("uk_namespace_env_app_live", new IndexSpecBO("ddc_namespace_env_app_t0",
                    List.of("tenant_id", "namespace_id", "env_code", "app_id"))),
            Map.entry("uk_config_item_lifecycle", new IndexSpecBO("ddc_config_item_t0",
                    List.of("tenant_id", "biz_code", "env", "app_code", "config_key", "deleted_at"))),
            Map.entry("uk_config_item_live", new IndexSpecBO("ddc_config_item_t0",
                    List.of("tenant_id", "biz_code", "env", "app_code", "config_key"))),
            Map.entry("uk_ai_resource_lifecycle", new IndexSpecBO("ddc_ai_resource_t0",
                    List.of("tenant_id", "biz_code", "namespace_id", "env_code", "app_code", "kind", "resource_key",
                            "deleted_at"))),
            Map.entry("uk_ai_resource_live", new IndexSpecBO("ddc_ai_resource_t0",
                    List.of("tenant_id", "biz_code", "namespace_id", "env_code", "app_code", "kind", "resource_key"))),
            Map.entry("uk_ai_draft_node_lifecycle", new IndexSpecBO("ddc_ai_draft_node_t0",
                    List.of("tenant_id", "resource_id", "path", "deleted_at"))),
            Map.entry("uk_ai_draft_node_live", new IndexSpecBO("ddc_ai_draft_node_t0",
                    List.of("tenant_id", "resource_id", "path"))),
            Map.entry("uk_instance_business", new IndexSpecBO("ddc_instance_t0",
                    List.of("tenant_id", "instance_id"))));
    private static final Map<String, Set<String>> TABLE_CONSTRAINTS = Map.ofEntries(
            Map.entry("ddc_list_definition_t0", Set.of("pk_list_definition", "uk_list_definition_identity", "fk_list_definition_activation")),
            Map.entry("ddc_list_template_t0", Set.of("pk_list_template", "uk_list_template_owner", "uk_list_template_list", "fk_list_template_scope", "ck_list_template_owner")),
            Map.entry("ddc_list_template_column_t0", Set.of("pk_list_template_column", "uk_list_template_column_order", "fk_list_template_column_template")),
            Map.entry("ddc_list_selection_t0", Set.of("pk_list_selection", "uk_list_selection_owner", "fk_list_selection_template")),
            Map.entry("ddc_i18n_page_t0", Set.of("pk_i18n_page", "uk_i18n_page_tenant_id", "fk_i18n_page_namespace",
                    "ck_i18n_page_code", "ck_i18n_page_draft", "ck_i18n_page_published")),
            Map.entry("ddc_biz_t0", Set.of("pk_biz", "uk_biz_tenant_id", "uk_biz_public")),
            Map.entry("ddc_env_t0", Set.of("pk_env", "uk_env_tenant_id", "uk_env_public")),
            Map.entry("ddc_app_t0", Set.of("pk_app", "uk_app_tenant_id", "uk_app_public")),
            Map.entry("ddc_namespace_t0", Set.of("pk_namespace", "uk_namespace_tenant_id", "uk_namespace_public")),
            Map.entry("ddc_namespace_env_app_t0", Set.of("pk_namespace_env_app", "uk_namespace_env_app_tenant_id",
                    "uk_namespace_env_app_public", "fk_namespace_env_app_namespace", "fk_namespace_env_app_app")),
            Map.entry("ddc_config_item_t0", Set.of("pk_config_item", "uk_config_item_tenant_id", "uk_config_item_public")),
            Map.entry("ddc_config_version_t0", Set.of("pk_config_version", "uk_config_version_tenant_id",
                    "uk_config_version_public", "uk_config_version_business", "fk_config_version_item")),
            Map.entry("ddc_publish_task_t0", Set.of("pk_publish_task", "uk_publish_task_tenant_id",
                    "uk_publish_task_public", "uk_publish_task_business", "fk_publish_task_config")),
            Map.entry("ddc_publish_ack_t0", Set.of("pk_publish_ack", "uk_publish_ack_tenant_id",
                    "uk_publish_ack_public", "uk_publish_ack_target")),
            Map.entry("ddc_instance_t0", Set.of("pk_instance", "uk_instance_tenant_id", "uk_instance_public")),
            Map.entry("ddc_operation_log_t0", Set.of("pk_operation_log", "uk_operation_log_tenant_id",
                    "uk_operation_log_public")),
            Map.entry("ddc_ai_resource_t0", Set.of("pk_ai_resource", "uk_ai_resource_tenant_id", "uk_ai_resource_kind",
                    "fk_ai_resource_namespace", "ck_ai_resource_key", "ck_ai_resource_draft_prompt",
                    "fk_ai_resource_current_version")),
            Map.entry("ddc_ai_version_t0", Set.of("pk_ai_version", "uk_ai_version_tenant_id", "uk_ai_version_no",
                    "uk_ai_version_owner", "uk_ai_version_kind", "fk_ai_version_resource", "fk_ai_version_source",
                    "ck_ai_version_content")),
            Map.entry("ddc_ai_draft_node_t0", Set.of("pk_ai_draft_node", "uk_ai_draft_node_tenant_id",
                    "fk_ai_draft_node_resource", "ck_ai_draft_node_path", "ck_ai_draft_node_content")),
            Map.entry("ddc_ai_version_node_t0", Set.of("pk_ai_version_node", "uk_ai_version_node_tenant_id",
                    "fk_ai_version_node_version", "fk_ai_version_node_parent", "ck_ai_version_node_path",
                    "ck_ai_version_node_content")),
            Map.entry("ddc_ai_publication_t0", Set.of("pk_ai_publication", "uk_ai_publication_tenant_id",
                    "uk_ai_publication_request", "fk_ai_publication_resource", "fk_ai_publication_previous",
                    "fk_ai_publication_target", "fk_ai_publication_source", "ck_ai_publication_source")),
            Map.entry("ddl_history", Set.of("pk_ddl_history", "uk_ddl_history_type_version")));

    @Qualifier("outboxManagedDdlInitializer")
    private final OutboxManagedDdlInitializer outboxDdlInitializer;

    @Qualifier("outboxSchemaMetadataValidator")
    private final OutboxSchemaMetadataValidator outboxSchemaMetadataValidator;

    @Qualifier("egonColaShardingRouteFingerprint")
    private final String routeFingerprint;

    @Qualifier("egon.cola.component.mybatis-plus.sharding-top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties")
    private final EgonColaShardingProperties sharding;

    @Qualifier("egonColaRoutingProfiles")
    private final Map<String, EgonColaRoutingProfileBO> routingProfiles;

    @Qualifier("outboxStateMachineObjectMapper")
    private final ObjectMapper objectMapper;

    @Qualifier("egonColaValidationUtils")
    private final ValidationUtils validationUtils;

    private final ResourcePatternResolver resources = new PathMatchingResourcePatternResolver();

    @Override
    public void afterSingletonsInstantiated() {
        Map<String, DataSource> primaries = outboxDdlInitializer.physicalMetadataDataSources(routeFingerprint);
        EgonColaDdlManifestBO manifest = loadTianshuManifest();
        if (DdcTenantIngressManagementPersistenceGuard.includes(manifest)) {
            DdcTenantIngressManagementPersistenceGuard.requireRoutes(sharding, routingProfiles);
        }
        if (primaries.size() == 1) {
            validateTianshuSchema(primaries.values().iterator().next(), routeFingerprint, manifest);
        } else {
            validateMultiPrimaryTianshuSchema(primaries, routeFingerprint, manifest, routingProfiles);
        }
        outboxSchemaMetadataValidator.validate();
        log.info("Tianshu database readiness validated: primaries={} tables={} routeFingerprint={}",
                primaries.size(), TIANSHU_TABLES.size() - 1 + DdcPermissionMetadataReadyValidator.tableCount(), routeFingerprint);
    }

    private static void validateMultiPrimaryTianshuSchema(Map<String, DataSource> primaries,
                                                          String routeFingerprint,
                                                          EgonColaDdlManifestBO manifest,
                                                          Map<String, EgonColaRoutingProfileBO> routingProfiles) {
        var bootProfile = routingProfiles.get("ddc_config_boot_binding_t0");
        var bootTargets = bootProfile == null ? null
                : bootProfile.actualNodes().get(new EgonColaRoutingProfileBO.PartitionKeyBO(0, 0));
        if (bootTargets == null || bootTargets.size() != 1) {
            throw new IllegalStateException("TIANSHU_BOOT_BINDING_ROUTE_MISSING");
        }
        String bootGroup = bootTargets.getFirst().group();
        DataSource bootPrimary = primaries.get(bootGroup);
        if (bootPrimary == null) {
            throw new IllegalStateException("TIANSHU_BOOT_BINDING_PRIMARY_MISSING: " + bootGroup);
        }

        var bizProfile = routingProfiles.get("ddc_biz");
        var shard0Targets = bizProfile == null ? null
                : bizProfile.actualNodes().get(new EgonColaRoutingProfileBO.PartitionKeyBO(0, 0));
        if (shard0Targets == null || shard0Targets.size() != 1) {
            throw new IllegalStateException("TIANSHU_SHARD_0_ROUTE_MISSING");
        }
        String shard0Group = shard0Targets.getFirst().group();
        DataSource shard0Primary = primaries.get(shard0Group);
        if (shard0Primary == null) {
            throw new IllegalStateException("TIANSHU_SHARD_0_PRIMARY_MISSING: " + shard0Group);
        }

        boolean multishard = manifest.scripts().stream().anyMatch(script -> "20261214_001".equals(script.version()));
        boolean bootSharesShard0 = bootGroup.equals(shard0Group);
        if (!bootSharesShard0 && DdcCloudDeliveryReadyValidator.isIncludedIn(manifest)) {
            try (Connection bootConn = bootPrimary.getConnection()) {
                bootConn.setSchema("public");
                bootConn.setReadOnly(true);
                validatePrimaryAndSchema(bootConn);
                DdcCloudDeliveryReadyValidator.validate(bootConn, multishard, true, false);
            } catch (SQLException failure) {
                throw new IllegalStateException("TIANSHU_BOOT_DATABASE_SCHEMA_NOT_READY", failure);
            }
        }
        validateTianshuSchema(shard0Primary, routeFingerprint, manifest, bootSharesShard0, true);

        Map<String, Set<String>> expectedShardTables = new java.util.LinkedHashMap<>();
        for (var profile : routingProfiles.values()) {
            if (profile.kind() == EgonColaRoutingProfileBO.TableKindEnum.SINGLE) {
                continue;
            }
            for (var targets : profile.actualNodes().values()) {
                for (var target : targets) {
                    if ("public".equals(target.schema())) {
                        expectedShardTables.computeIfAbsent(target.group(), ignored -> new LinkedHashSet<>())
                                .add(target.table());
                    }
                }
            }
        }
        for (var entry : expectedShardTables.entrySet()) {
            DataSource shardDs = primaries.get(entry.getKey());
            if (shardDs == null) {
                throw new IllegalStateException("TIANSHU_SHARD_PRIMARY_MISSING: " + entry.getKey());
            }
            try (Connection conn = shardDs.getConnection()) {
                conn.setSchema("public");
                conn.setReadOnly(true);
                validatePrimaryAndSchema(conn);
                DatabaseMetaData md = conn.getMetaData();
                for (String physicalTable : entry.getValue()) {
                    try (ResultSet relations = md.getTables(null, "public", physicalTable, new String[]{"TABLE"})) {
                        if (!relations.next() || !physicalTable.equals(relations.getString("TABLE_NAME"))) {
                            throw new IllegalStateException("TIANSHU_SHARD_TABLE_MISSING: "
                                    + entry.getKey() + "." + physicalTable);
                        }
                    }
                }
                validateHistory(conn, manifest, routeFingerprint);
            } catch (SQLException failure) {
                throw new IllegalStateException("TIANSHU_SHARD_DATABASE_SCHEMA_NOT_READY: " + entry.getKey(), failure);
            }
        }
    }

    /** Validates the Tianshu history and relations through the same read-only physical PRIMARY. */
    public static void validateTianshuSchema(DataSource primary, String routeFingerprint,
                                              EgonColaDdlManifestBO manifest) {
        validateTianshuSchema(primary, routeFingerprint, manifest, true, true);
    }

    private static void validateTianshuSchema(DataSource primary, String routeFingerprint,
                                              EgonColaDdlManifestBO manifest,
                                              boolean includeBoot, boolean includeSharded) {
        Objects.requireNonNull(primary, "primary");
        Objects.requireNonNull(manifest, "manifest");
        if (routeFingerprint == null || !routeFingerprint.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("TIANSHU_DDL_ROUTE_FINGERPRINT_REQUIRED");
        }
        if (!"tianshu".equals(manifest.family()) || manifest.scripts().isEmpty()) {
            throw new IllegalArgumentException("TIANSHU_DDL_MANIFEST_INVALID");
        }
        validateManifestResourceChecksum(manifest);
        boolean cloudDelivery = DdcCloudDeliveryReadyValidator.isIncludedIn(manifest);
        boolean nativeRollout = DdcCloudDeliveryReadyValidator.includesNativeRollout(manifest);
        boolean serviceObservation = DdcCloudDeliveryReadyValidator.includesServiceObservation(manifest);
        boolean multishard = manifest.scripts().stream().anyMatch(script -> "20261214_001".equals(script.version()));

        try (Connection connection = primary.getConnection()) {
            connection.setSchema("public");
            connection.setReadOnly(true);
            DatabaseMetaData metadata = connection.getMetaData();
            if (!"PostgreSQL".equals(metadata.getDatabaseProductName())) {
                throw new IllegalStateException("TIANSHU_POSTGRESQL_REQUIRED");
            }
            validatePrimaryAndSchema(connection);
            validateTables(metadata);
            validateColumns(metadata, cloudDelivery, nativeRollout, multishard);
            validateLifecycleIndexes(metadata);
            validateLifecycleIndexPredicates(connection);
            validateNamedConstraints(connection);
            DdcPermissionMetadataReadyValidator.validate(connection, multishard);
            DdcListTemplateReadyValidator.validate(connection);
            if (cloudDelivery) {
                DdcCloudDeliveryReadyValidator.validate(connection, multishard, includeBoot, includeSharded);
            }
            if (nativeRollout) {
                DdcCloudDeliveryReadyValidator.validateNativeRollout(connection, multishard);
            }
            if (serviceObservation) {
                DdcCloudDeliveryReadyValidator.validateServiceObservation(connection, multishard);
            }
            if (manifest.scripts().stream().anyMatch(script -> "20261123_001".equals(script.version()))) {
                validateBootstrapReceipt(connection);
            }
            if (manifest.scripts().stream().anyMatch(script -> DdcTenantIngressPersistenceGuard.SCHEMA_VERSION.equals(script.version()))) {
                validateTenantIngressTables(metadata, connection, manifest.scripts().stream()
                        .anyMatch(script -> "20261202_003".equals(script.version())), multishard);
            }
            if (DdcTenantIngressManagementPersistenceGuard.includes(manifest)) {
                DdcTenantIngressManagementPersistenceGuard.validateSchema(metadata, connection, multishard);
            }
            validateHistory(connection, manifest, routeFingerprint);
        } catch (SQLException failure) {
            throw new IllegalStateException("TIANSHU_DATABASE_SCHEMA_NOT_READY", failure);
        }
    }

    private static void validateTenantIngressTables(DatabaseMetaData metadata, Connection connection,
            boolean routePublication, boolean multishard) throws SQLException {
        Set<String> common = new LinkedHashSet<>(Set.of("id", "tenant_id", "create_user_id", "create_time", "update_user_id",
                "update_time", "deleted_at", "version", "fence"));
        if (multishard) {
            common.add("org_id");
            common.add("dept_id");
        }
        Map<String, Set<String>> required = Map.of(
                "ddc_tenant_ingress_binding", Set.of("environment", "host", "identity_tenant_id", "revoked"),
                "ddc_tenant_ingress_snapshot", Set.of("binding_id", "revision", "digest", "material", "state"));
        for (String logicalTable : DdcTenantIngressPersistenceGuard.TABLES) {
            String physicalTable = logicalTable + "_t0";
            Set<String> expected = new LinkedHashSet<>(common);
            expected.addAll(required.get(logicalTable));
            boolean snapshotLifecycle = routePublication && "ddc_tenant_ingress_snapshot".equals(logicalTable);
            Set<String> lifecycleColumns = snapshotLifecycle ? Set.of("drain_observed_at", "retired_at") : Set.of();
            expected.addAll(lifecycleColumns);
            Set<String> actual = new LinkedHashSet<>();
            try (ResultSet rows = metadata.getColumns(null, "public", physicalTable, null)) {
                while (rows.next()) {
                    String column = rows.getString("COLUMN_NAME");
                    if (lifecycleColumns.contains(column) && (!"timestamptz".equals(rows.getString("TYPE_NAME"))
                            || rows.getInt("NULLABLE") != DatabaseMetaData.columnNullable)) {
                        throw new IllegalStateException("TIANSHU_TENANT_INGRESS_LIFECYCLE_SCHEMA_MISMATCH: " + column);
                    }
                    actual.add(column);
                }
            }
            if (!actual.equals(expected)) {
                throw new IllegalStateException("TIANSHU_TENANT_INGRESS_SCHEMA_MISMATCH: " + physicalTable);
            }
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT 1 FROM pg_trigger WHERE tgrelid = to_regclass(?) AND tgname = ?
                      AND tgenabled IN ('O', 'A') AND NOT tgisinternal AND (NOT ? OR tgtype = 31)
                    """)) {
                statement.setString(1, "public." + physicalTable);
                statement.setString(2, logicalTable + "_immutable");
                statement.setBoolean(3, snapshotLifecycle);
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next()) throw new IllegalStateException("TIANSHU_TENANT_INGRESS_GUARD_MISSING: " + physicalTable);
                }
            }
        }
        if (routePublication) {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT COUNT(*) FROM pg_constraint WHERE convalidated AND (
                        (conrelid = 'public.ddc_tenant_ingress_snapshot_t0'::regclass
                            AND conname = 'ck_ingress_snapshot_route_drain')
                     OR (conrelid = 'public.ddc_tenant_ingress_desired_t0'::regclass
                            AND conname = 'ck_ingress_desired_route_state'))
                    """)) {
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next() || rows.getInt(1) != 2) {
                        throw new IllegalStateException("TIANSHU_TENANT_INGRESS_LIFECYCLE_CONSTRAINTS_MISSING");
                    }
                }
            }
        }
    }

    private static void validateBootstrapReceipt(Connection connection) throws SQLException {
        String table = "ddc_metadata_bootstrap_receipt_t0";
        Map<String, String> types = Map.of("tenant_id", "int8", "operation_id", "varchar", "command_digest", "bpchar",
                "receipt", "text", "recorded_at", "timestamptz");
        Set<String> actual = new LinkedHashSet<>();
        try (var columns = connection.getMetaData().getColumns(null, "public", table, null)) {
            while (columns.next()) {
                String name = columns.getString("COLUMN_NAME");
                actual.add(name);
                if (!types.getOrDefault(name, "").equals(columns.getString("TYPE_NAME"))
                        || columns.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls
                        || "operation_id".equals(name) && columns.getInt("COLUMN_SIZE") != 36
                        || "command_digest".equals(name) && columns.getInt("COLUMN_SIZE") != 64
                        || "recorded_at".equals(name) && columns.getInt("DECIMAL_DIGITS") != 6) {
                    throw new IllegalStateException("TIANSHU_PAC_RECEIPT_COLUMN_MISMATCH: " + name);
                }
            }
        }
        if (!actual.equals(types.keySet())) throw new IllegalStateException("TIANSHU_PAC_RECEIPT_COLUMNS_MISSING");
        Map<Short, String> primaryKey = new java.util.TreeMap<>();
        try (var keys = connection.getMetaData().getPrimaryKeys(null, "public", table)) {
            while (keys.next()) {
                if (!"pk_tianshu_metadata_bootstrap_receipt".equals(keys.getString("PK_NAME"))) {
                    throw new IllegalStateException("TIANSHU_PAC_RECEIPT_PRIMARY_KEY_MISMATCH");
                }
                primaryKey.put(keys.getShort("KEY_SEQ"), keys.getString("COLUMN_NAME"));
            }
        }
        if (!List.copyOf(primaryKey.values()).equals(List.of("tenant_id", "operation_id"))) {
            throw new IllegalStateException("TIANSHU_PAC_RECEIPT_PRIMARY_KEY_MISMATCH");
        }
        Map<String, String> checks = new java.util.HashMap<>();
        try (var statement = connection.prepareStatement("SELECT c.conname, pg_catalog.pg_get_constraintdef(c.oid) "
                + "FROM pg_catalog.pg_constraint c JOIN pg_catalog.pg_class t ON t.oid=c.conrelid "
                + "JOIN pg_catalog.pg_namespace n ON n.oid=t.relnamespace WHERE n.nspname='public' AND t.relname=?")) {
            statement.setString(1, table);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) checks.put(rows.getString(1), rows.getString(2).toLowerCase(java.util.Locale.ROOT));
            }
        }
        String tenant = normalizedReceiptCheck(checks, "ck_metadata_bootstrap_receipt_tenant");
        String operation = normalizedReceiptCheck(checks, "ck_metadata_bootstrap_receipt_operation");
        String digest = normalizedReceiptCheck(checks, "ck_metadata_bootstrap_receipt_digest");
        String length = normalizedReceiptCheck(checks, "ck_metadata_bootstrap_receipt_length");
        String utf16Length = "char_lengthreceipt+char_lengthregexp_replacereceipt,'["
                + Character.toString(1) + "-" + Character.toString(0xffff) + "]','','g'";
        if (!tenant.equals("checktenant_id>0")
                || !operation.equals("checkoperation_id~'^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'")
                || !digest.equals("checkcommand_digest~'^[0-9a-f]{64}$'")
                || !length.equals("check" + utf16Length + ">=1and" + utf16Length + "<=1048576")) {
            throw new IllegalStateException("TIANSHU_PAC_RECEIPT_CONSTRAINT_MISMATCH");
        }
    }

    private static String normalizedReceiptCheck(Map<String, String> checks, String name) {
        String value = checks.get(name);
        if (value == null) throw new IllegalStateException("TIANSHU_PAC_RECEIPT_CONSTRAINT_MISSING: " + name);
        return value.replaceAll("\\s+", "").replace("(", "").replace(")", "").replace("::text", "");
    }

    private EgonColaDdlManifestBO loadTianshuManifest() {
        String resourcePath = "classpath*:" + TIANSHU_MANIFEST;
        try {
            var matches = resources.getResources(resourcePath);
            if (matches.length != 1) {
                throw new IllegalStateException("TIANSHU_DDL_MANIFEST_RESOURCE_AMBIGUOUS");
            }
            try (var input = matches[0].getInputStream()) {
                EgonColaDdlManifestBO manifest = objectMapper.readValue(input, EgonColaDdlManifestBO.class);
                validationUtils.validate(manifest);
                return manifest;
            }
        } catch (IOException failure) {
            throw new IllegalStateException("TIANSHU_DDL_MANIFEST_UNREADABLE", failure);
        }
    }

    private static void validatePrimaryAndSchema(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT current_schema(), pg_is_in_recovery()")) {
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next() || !"public".equals(row.getString(1))) {
                    throw new IllegalStateException("TIANSHU_PUBLIC_SCHEMA_REQUIRED");
                }
                if (row.getBoolean(2)) {
                    throw new IllegalStateException("TIANSHU_PRIMARY_REQUIRED");
                }
            }
        }
    }

    private static void validateTables(DatabaseMetaData metadata) throws SQLException {
        for (String table : TIANSHU_TABLES) {
            try (ResultSet relations = metadata.getTables(null, "public", table, new String[]{"TABLE"})) {
                if (!relations.next() || !table.equals(relations.getString("TABLE_NAME"))) {
                    throw new IllegalStateException("TIANSHU_SCHEMA_TABLE_MISSING: " + table);
                }
            }
        }
    }

    private static final Set<String> NON_EGON_MODEL_TABLES = Set.of(
            "ddc_list_definition_t0", "ddc_list_template_t0", "ddc_list_template_column_t0",
            "ddc_list_selection_t0", "ddl_history");

    private static void validateColumns(DatabaseMetaData metadata, boolean cloudDelivery, boolean nativeRollout,
                                        boolean multishard)
            throws SQLException {
        for (String table : TIANSHU_TABLES) {
            Set<String> actual = new LinkedHashSet<>();
            try (ResultSet columns = metadata.getColumns(null, "public", table, null)) {
                while (columns.next()) {
                    actual.add(columns.getString("COLUMN_NAME").toLowerCase(java.util.Locale.ROOT));
                }
            }
            Set<String> expected = TABLE_COLUMNS.get(table);
            if (multishard && !NON_EGON_MODEL_TABLES.contains(table)) {
                expected = new LinkedHashSet<>(expected);
                expected.add("org_id");
                expected.add("dept_id");
            }
            if (cloudDelivery && "ddc_config_version_t0".equals(table)) {
                expected = new LinkedHashSet<>(expected);
                expected.add("manifest_json");
            }
            if (nativeRollout && "ddc_publish_task_t0".equals(table)) {
                expected = new LinkedHashSet<>(expected);
                expected.add("platform_evidence");
            }
            if (!expected.equals(actual)) {
                throw new IllegalStateException("TIANSHU_SCHEMA_COLUMN_SET_MISMATCH: " + table);
            }
        }
    }

    private static void validateLifecycleIndexes(DatabaseMetaData metadata) throws SQLException {
        Map<String, Map<String, IndexDefinitionBO>> byTable = new HashMap<>();
        for (String table : LIFECYCLE_INDEXES.values().stream().map(IndexSpecBO::table).distinct().toList()) {
            Map<String, Map<Short, String>> columns = new HashMap<>();
            Map<String, Boolean> unique = new HashMap<>();
            try (ResultSet indexes = metadata.getIndexInfo(null, "public", table, false, false)) {
                while (indexes.next()) {
                    String name = indexes.getString("INDEX_NAME");
                    String column = indexes.getString("COLUMN_NAME");
                    if (name == null || column == null) {
                        continue;
                    }
                    unique.put(name, !indexes.getBoolean("NON_UNIQUE"));
                    columns.computeIfAbsent(name, ignored -> new TreeMap<>())
                            .put(indexes.getShort("ORDINAL_POSITION"), column.toLowerCase(java.util.Locale.ROOT));
                }
            }
            Map<String, IndexDefinitionBO> definitions = new HashMap<>();
            columns.forEach((name, orderedColumns) -> definitions.put(name,
                    new IndexDefinitionBO(List.copyOf(orderedColumns.values()), Boolean.TRUE.equals(unique.get(name)))));
            byTable.put(table, definitions);
        }
        LIFECYCLE_INDEXES.forEach((name, expected) -> {
            IndexDefinitionBO actual = byTable.getOrDefault(expected.table(), Map.of()).get(name);
            if (actual == null || !actual.unique() || !expected.columns().equals(actual.columns())) {
                throw new IllegalStateException("TIANSHU_SCHEMA_INDEX_MISMATCH: " + name);
            }
        });
    }

    private static void validateNamedConstraints(Connection connection) throws SQLException {
        String tables = TIANSHU_TABLES.stream().map(table -> "'" + table + "'")
                .collect(java.util.stream.Collectors.joining(","));
        String sql = "SELECT t.relname,c.conname FROM pg_catalog.pg_constraint c "
                + "JOIN pg_catalog.pg_class t ON t.oid=c.conrelid "
                + "JOIN pg_catalog.pg_namespace n ON n.oid=t.relnamespace "
                + "WHERE n.nspname='public' AND t.relname IN (" + tables + ")";
        Map<String, Set<String>> actual = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                actual.computeIfAbsent(rows.getString(1), ignored -> new LinkedHashSet<>()).add(rows.getString(2));
            }
        }
        TABLE_CONSTRAINTS.forEach((table, expected) -> {
            Set<String> missing = new LinkedHashSet<>(expected);
            missing.removeAll(actual.getOrDefault(table, Set.of()));
            if (!missing.isEmpty()) {
                throw new IllegalStateException("TIANSHU_SCHEMA_CONSTRAINT_MISSING: "
                        + table + '.' + missing.iterator().next());
            }
        });
    }

    private static void validateLifecycleIndexPredicates(Connection connection) throws SQLException {
        String names = LIFECYCLE_INDEXES.keySet().stream().filter(name -> name.endsWith("_live"))
                .map(name -> "'" + name + "'").collect(java.util.stream.Collectors.joining(","));
        String sql = "SELECT i.relname, pg_catalog.pg_get_expr(x.indpred, x.indrelid) "
                + "FROM pg_catalog.pg_index x JOIN pg_catalog.pg_class i ON i.oid=x.indexrelid "
                + "JOIN pg_catalog.pg_class t ON t.oid=x.indrelid "
                + "JOIN pg_catalog.pg_namespace n ON n.oid=t.relnamespace "
                + "WHERE n.nspname='public' AND i.relname IN (" + names + ")";
        Map<String, String> actual = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                actual.put(rows.getString(1), rows.getString(2));
            }
        }
        for (String name : LIFECYCLE_INDEXES.keySet().stream().filter(index -> index.endsWith("_live")).toList()) {
            String predicate = actual.get(name);
            String normalized = predicate == null ? "" : predicate.toLowerCase(java.util.Locale.ROOT)
                    .replaceAll("[()\\s]+", "");
            if (!"deleted_atisnull".equals(normalized)) {
                throw new IllegalStateException("TIANSHU_SCHEMA_INDEX_PREDICATE_MISMATCH: " + name);
            }
        }
    }

    private static void validateHistory(Connection connection, EgonColaDdlManifestBO manifest,
                                        String routeFingerprint) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT script,type,version,checksum,route_fingerprint,tenant_id "
                        + "FROM public.ddl_history ORDER BY version");
             ResultSet rows = statement.executeQuery()) {
            List<EgonColaDdlManifestBO.ScriptBO> scripts = manifest.scripts();
            int index = 0;
            boolean first = true;
            while (rows.next()) {
                if (first) {
                    index = manifest.startingIndex(rows.getString(3));
                    first = false;
                }
                if (index >= scripts.size()) {
                    throw new IllegalStateException("TIANSHU_DDL_HISTORY_PREFIX_MISMATCH");
                }
                EgonColaDdlManifestBO.ScriptBO script = scripts.get(index++);
                if (!script.path().equals(rows.getString(1)) || !"SQL".equals(rows.getString(2))
                        || !script.version().equals(rows.getString(3)) || !script.sha256().equals(rows.getString(4))
                        || !routeFingerprint.equals(rows.getString(5)) || rows.getLong(6) != 0) {
                    throw new IllegalStateException("TIANSHU_DDL_HISTORY_PREFIX_MISMATCH");
                }
            }
            if (first || index != scripts.size()) {
                throw new IllegalStateException("TIANSHU_DDL_HISTORY_INCOMPLETE");
            }
        }
    }

    private static void validateManifestResourceChecksum(EgonColaDdlManifestBO manifest) {
        try {
            for (EgonColaDdlManifestBO.ScriptBO script : manifest.scripts()) {
                var matches = DdcDatabaseReadyValidator.class.getClassLoader().getResources(script.path());
                if (!matches.hasMoreElements()) {
                    throw new IllegalStateException("TIANSHU_DDL_MANIFEST_RESOURCE_MISSING");
                }
                var resource = matches.nextElement();
                if (matches.hasMoreElements()) {
                    throw new IllegalStateException("TIANSHU_DDL_MANIFEST_RESOURCE_AMBIGUOUS");
                }
                try (InputStream input = resource.openStream()) {
                    String actual = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                            .digest(input.readAllBytes()));
                    if (!script.sha256().equals(actual)) {
                        throw new IllegalStateException("TIANSHU_DDL_MANIFEST_RESOURCE_CHECKSUM_MISMATCH");
                    }
                }
            }
        } catch (IOException failure) {
            throw new IllegalStateException("TIANSHU_DDL_MANIFEST_RESOURCE_UNREADABLE", failure);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private record IndexSpecBO(String table, List<String> columns) {
    }

    private record IndexDefinitionBO(List<String> columns, boolean unique) {
    }
}
