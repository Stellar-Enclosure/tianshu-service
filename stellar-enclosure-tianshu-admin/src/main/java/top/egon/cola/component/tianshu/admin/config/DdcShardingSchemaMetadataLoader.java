package top.egon.cola.component.tianshu.admin.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.shardingsphere.driver.jdbc.core.datasource.ShardingSphereDataSource;
import org.apache.shardingsphere.infra.metadata.database.ShardingSphereDatabase;
import org.apache.shardingsphere.infra.metadata.database.schema.builder.GenericSchemaBuilder;
import org.apache.shardingsphere.infra.metadata.database.schema.builder.GenericSchemaBuilderMaterial;
import org.apache.shardingsphere.infra.metadata.database.schema.model.ShardingSphereSchema;
import org.apache.shardingsphere.mode.manager.ContextManager;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;
import top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties;

import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Map;

/**
 * Ensures non-default schema tables (such as {@code egon_outbox.egon_cola_outbox_message}) are loaded
 * into ShardingSphere metadata after singletons initialize and before SmartLifecycle workers (OutboxPoller)
 * start, avoiding BeanPostProcessor early-instantiation ordering issues in Admin applications.
 */
@Slf4j
@Component("ddcShardingSchemaMetadataLoader")
@RequiredArgsConstructor
public class DdcShardingSchemaMetadataLoader implements SmartInitializingSingleton {

    private final BeanFactory beanFactory;
    private final ObjectProvider<EgonColaShardingProperties> shardingPropertiesProvider;

    @Override
    public void afterSingletonsInstantiated() {
        if (!beanFactory.containsBean("dataSource")) {
            return;
        }
        Object candidate = beanFactory.getBean("dataSource");
        if (!(candidate instanceof DataSource dataSource)) {
            return;
        }
        EgonColaShardingProperties shardingProperties = shardingPropertiesProvider.getIfAvailable();
        if (shardingProperties == null) {
            return;
        }
        try {
            ensureNonDefaultSchemaTablesLoaded(dataSource, shardingProperties);
        } catch (Exception failure) {
            throw new IllegalStateException("TIANSHU_SHARDING_SCHEMA_METADATA_LOAD_FAILED", failure);
        }
    }

    public static void ensureNonDefaultSchemaTablesLoaded(
            DataSource dataSource, EgonColaShardingProperties shardingProperties) throws Exception {
        ShardingSphereDataSource shardingDataSource = unwrapShardingDataSource(dataSource);
        if (shardingDataSource == null
                || shardingProperties == null
                || shardingProperties.getTables() == null) {
            return;
        }
        Field cmField = ShardingSphereDataSource.class.getDeclaredField("contextManager");
        cmField.setAccessible(true);
        ContextManager contextManager = (ContextManager) cmField.get(shardingDataSource);
        Field dbNameField = ShardingSphereDataSource.class.getDeclaredField("databaseName");
        dbNameField.setAccessible(true);
        String databaseName = (String) dbNameField.get(shardingDataSource);
        ShardingSphereDatabase database = contextManager.getDatabase(databaseName);
        if (database == null) {
            return;
        }
        for (Map.Entry<String, EgonColaShardingProperties.TableProperties> entry : shardingProperties.getTables().entrySet()) {
            String tableName = entry.getKey();
            EgonColaShardingProperties.TableProperties tableProps = entry.getValue();
            String schemaName = tableProps == null ? null : tableProps.schema();
            if (schemaName == null || schemaName.isBlank() || "public".equalsIgnoreCase(schemaName)) {
                continue;
            }
            ShardingSphereSchema existingSchema = database.getSchema(schemaName);
            if (existingSchema != null && existingSchema.containsTable(tableName)) {
                continue;
            }
            GenericSchemaBuilderMaterial material = new GenericSchemaBuilderMaterial(
                    database.getResourceMetaData().getStorageUnits(),
                    database.getRuleMetaData().getRules(),
                    contextManager.getMetaDataContexts().getMetaData().getProps(),
                    schemaName);
            Map<String, ShardingSphereSchema> loaded = GenericSchemaBuilder.build(
                    Collections.singleton(tableName), database.getProtocolType(), material);
            ShardingSphereSchema builtSchema = loaded.get(schemaName);
            if (builtSchema != null && builtSchema.containsTable(tableName)) {
                if (existingSchema == null) {
                    database.addSchema(builtSchema);
                } else {
                    existingSchema.putTable(builtSchema.getTable(tableName));
                }
                log.info("loaded non-default schema table metadata into ShardingSphere: schema={} table={}",
                        schemaName, tableName);
            }
        }
    }

    private static ShardingSphereDataSource unwrapShardingDataSource(DataSource dataSource) {
        if (dataSource instanceof ShardingSphereDataSource sharding) {
            return sharding;
        }
        if (dataSource == null) {
            return null;
        }
        try {
            if (dataSource.isWrapperFor(ShardingSphereDataSource.class)) {
                return dataSource.unwrap(ShardingSphereDataSource.class);
            }
        } catch (SQLException | AbstractMethodError | UnsupportedOperationException ignored) {
            return null;
        }
        return null;
    }
}
