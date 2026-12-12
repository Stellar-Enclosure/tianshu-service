package top.egon.cola.component.tianshu.admin.modeling;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component("tianshuModelingSchemaInitializer")
public class TianshuModelingSchemaInitializer implements SmartInitializingSingleton {

    private final JdbcTemplate jdbc;
    private final boolean autoInit;

    public TianshuModelingSchemaInitializer(
            @Qualifier("tianshuModelingJdbcTemplate") JdbcTemplate jdbc,
            @Value("${tianshu.modeling.auto-init:true}") boolean autoInit) {
        this.jdbc = jdbc;
        this.autoInit = autoInit;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (!autoInit) {
            return;
        }
        initializeSchema();
    }

    public void initializeSchema() {
        DataSource ds = jdbc.getDataSource();
        if (ds == null) {
            return;
        }
        try (var conn = ds.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            if (product != null && !product.toLowerCase().contains("postgresql") && !product.toLowerCase().contains("h2")) {
                log.info("Skipping Tianshu Enterprise Modeling schema auto-init on unsupported dialect: {}", product);
                return;
            }
        } catch (Exception ex) {
            log.warn("Could not inspect DataSource metadata for Tianshu Enterprise Modeling: {}", ex.getMessage());
            return;
        }
        try {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
            populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
            populator.setContinueOnError(false);
            populator.addScript(new ClassPathResource("db/modeling/tianshu_enterprise_modeling_init.sql"));
            populator.execute(ds);
            log.info("Tianshu Enterprise Modeling 6 master data tables & platform baseline (tenant_id=0) initialized");
        } catch (Exception ex) {
            log.warn("Tianshu Enterprise Modeling schema initialization failed: {}", ex.getMessage());
            throw new IllegalStateException("Failed to initialize Tianshu Enterprise Modeling schema", ex);
        }
    }
}
