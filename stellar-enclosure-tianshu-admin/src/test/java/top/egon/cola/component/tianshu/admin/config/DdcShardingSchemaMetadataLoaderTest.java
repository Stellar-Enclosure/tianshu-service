package top.egon.cola.component.tianshu.admin.config;

import org.apache.shardingsphere.database.connector.core.type.DatabaseType;
import org.apache.shardingsphere.driver.jdbc.core.datasource.ShardingSphereDataSource;
import org.apache.shardingsphere.infra.config.props.ConfigurationProperties;
import org.apache.shardingsphere.infra.metadata.ShardingSphereMetaData;
import org.apache.shardingsphere.infra.metadata.database.ShardingSphereDatabase;
import org.apache.shardingsphere.infra.metadata.database.resource.ResourceMetaData;
import org.apache.shardingsphere.infra.metadata.database.rule.RuleMetaData;
import org.apache.shardingsphere.infra.metadata.database.schema.builder.GenericSchemaBuilder;
import org.apache.shardingsphere.infra.metadata.database.schema.builder.GenericSchemaBuilderMaterial;
import org.apache.shardingsphere.infra.metadata.database.schema.model.ShardingSphereColumn;
import org.apache.shardingsphere.infra.metadata.database.schema.model.ShardingSphereSchema;
import org.apache.shardingsphere.infra.metadata.database.schema.model.ShardingSphereTable;
import org.apache.shardingsphere.infra.spi.type.typed.TypedSPILoader;
import org.apache.shardingsphere.mode.manager.ContextManager;
import org.apache.shardingsphere.mode.metadata.MetaDataContexts;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties;
import top.egon.cola.component.common.mybatis.sharding.EgonColaShardingProperties.TableProperties;

import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.sql.Types;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DdcShardingSchemaMetadataLoaderTest {

    @Test
    void loadsMissingNonDefaultSchemaOutboxTablesAfterSingletonsInstantiate() throws Exception {
        DatabaseType postgresType = TypedSPILoader.getService(DatabaseType.class, "PostgreSQL");
        ShardingSphereSchema publicSchema = new ShardingSphereSchema("public", postgresType);
        ShardingSphereSchema existingOutboxSchema = new ShardingSphereSchema("egon_outbox", postgresType);
        existingOutboxSchema.putTable(new ShardingSphereTable(
                "egon_cola_outbox_queue_member", List.of(), List.of(), List.of()));

        ResourceMetaData resourceMetaData = mock(ResourceMetaData.class);
        when(resourceMetaData.getStorageUnits()).thenReturn(Map.of());
        RuleMetaData ruleMetaData = new RuleMetaData(List.of());
        ShardingSphereDatabase database = new ShardingSphereDatabase(
                "egon", postgresType, resourceMetaData, ruleMetaData, List.of(publicSchema, existingOutboxSchema));

        ContextManager contextManager = mock(ContextManager.class);
        MetaDataContexts metaDataContexts = mock(MetaDataContexts.class);
        ShardingSphereMetaData globalMetaData = mock(ShardingSphereMetaData.class);
        when(globalMetaData.getProps()).thenReturn(new ConfigurationProperties(new Properties()));
        when(metaDataContexts.getMetaData()).thenReturn(globalMetaData);
        when(contextManager.getMetaDataContexts()).thenReturn(metaDataContexts);
        when(contextManager.getDatabase("egon")).thenReturn(database);

        ShardingSphereDataSource shardingDataSource = allocateShardingDataSource(contextManager, "egon");
        DataSource wrappedDataSource = mock(DataSource.class);
        when(wrappedDataSource.isWrapperFor(ShardingSphereDataSource.class)).thenReturn(true);
        when(wrappedDataSource.unwrap(ShardingSphereDataSource.class)).thenReturn(shardingDataSource);

        Map<String, TableProperties> tables = new LinkedHashMap<>();
        tables.put("ddc_biz", new TableProperties(
                "STANDARD_TENANT_ID", null, "tenant_id", null, null, "public", List.of("tianshu_0", "tianshu_1"), 4, null, null, null));
        tables.put("egon_cola_outbox_queue_member", new TableProperties(
                "SINGLE", "tianshu_single", null, null, null, "egon_outbox"));
        tables.put("egon_cola_outbox_message", new TableProperties(
                "STANDARD_TENANT_ID", null, "tenant_id", List.of("tenant_id", "shard_slot"), null,
                "egon_outbox", List.of("tianshu_0", "tianshu_1"), 4, null, null, null));
        EgonColaShardingProperties properties = EgonColaShardingProperties.builder()
                .mode(EgonColaShardingProperties.ModeEnum.SHARDING)
                .configStyle(EgonColaShardingProperties.ConfigStyleEnum.STRATEGY)
                .transactionDefaultType("LOCAL")
                .dataSources(List.of())
                .tables(tables)
                .build();

        ShardingSphereTable builtOutboxTable = new ShardingSphereTable(
                "egon_cola_outbox_message",
                List.of(new ShardingSphereColumn("id", Types.BIGINT, true, false, false, true, false, false),
                        new ShardingSphereColumn("shard_slot", Types.INTEGER, false, false, false, true, false, false)),
                List.of(),
                List.of());
        ShardingSphereSchema builtSchema = new ShardingSphereSchema("egon_outbox", postgresType);
        builtSchema.putTable(builtOutboxTable);

        BeanFactory emptyFactory = mock(BeanFactory.class);
        when(emptyFactory.containsBean("dataSource")).thenReturn(false);

        BeanFactory beanFactory = mock(BeanFactory.class);
        when(beanFactory.containsBean("dataSource")).thenReturn(true);
        when(beanFactory.getBean("dataSource")).thenReturn(wrappedDataSource);

        @SuppressWarnings("unchecked")
        ObjectProvider<EgonColaShardingProperties> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(properties);

        try (MockedStatic<GenericSchemaBuilder> mockedBuilder = mockStatic(GenericSchemaBuilder.class)) {
            mockedBuilder.when(() -> GenericSchemaBuilder.build(
                            eq(Collections.singleton("egon_cola_outbox_message")),
                            eq(postgresType),
                            any(GenericSchemaBuilderMaterial.class)))
                    .thenAnswer(invocation -> {
                        GenericSchemaBuilderMaterial material = invocation.getArgument(2);
                        assertThat(material.getDefaultSchemaName()).isEqualTo("egon_outbox");
                        return Map.of("egon_outbox", builtSchema);
                    });

            new DdcShardingSchemaMetadataLoader(emptyFactory, provider).afterSingletonsInstantiated();
            verify(provider, never()).getIfAvailable();

            new DdcShardingSchemaMetadataLoader(beanFactory, provider).afterSingletonsInstantiated();
            assertThat(database.getSchema("egon_outbox").containsTable("egon_cola_outbox_message")).isTrue();
            assertThat(database.getSchema("egon_outbox").containsTable("egon_cola_outbox_queue_member")).isTrue();

            mockedBuilder.verify(() -> GenericSchemaBuilder.build(
                    eq(Collections.singleton("egon_cola_outbox_message")),
                    eq(postgresType),
                    any(GenericSchemaBuilderMaterial.class)));
            mockedBuilder.verifyNoMoreInteractions();
        }
    }

    private static ShardingSphereDataSource allocateShardingDataSource(
            ContextManager contextManager, String databaseName) throws Exception {
        ShardingSphereDataSource instance = mock(ShardingSphereDataSource.class);
        Field cmField = ShardingSphereDataSource.class.getDeclaredField("contextManager");
        cmField.setAccessible(true);
        cmField.set(instance, contextManager);
        Field dbField = ShardingSphereDataSource.class.getDeclaredField("databaseName");
        dbField.setAccessible(true);
        dbField.set(instance, databaseName);
        return instance;
    }
}
