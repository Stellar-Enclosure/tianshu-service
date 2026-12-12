package top.egon.cola.component.tianshu.admin.modeling;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TianshuModelingIntegrationTest {

    private TianshuModelingService service;
    private TianshuTenantBootstrapConsumer consumer;
    private final TianshuModelingActor superActor = new TianshuModelingActor(1L, "control", true, 1001L, "stellar-tester");
    private final TianshuModelingActor tenantActor = new TianshuModelingActor(2L, "test1", false, 1002L, "tenant-admin");

    @BeforeEach
    void setUp() {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:ts_modeling_" + System.nanoTime() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        new TianshuModelingSchemaInitializer(jdbc, true).initializeSchema();
        this.service = new TianshuModelingService(jdbc);
        this.consumer = new TianshuTenantBootstrapConsumer(service);
    }

    @Test
    void shouldManagePlatformBaselineDeriveForTenantsAndHandleBootstrapConsumer() {
        // 1. Platform baseline access restricted to super-admin
        assertThatThrownBy(() -> service.listCurrencies(tenantActor, "PLATFORM", null, null, null))
                .isInstanceOf(TianshuModelingException.class);

        List<Map<String, Object>> baselineCurrencies = service.listCurrencies(superActor, "PLATFORM", null, null, null);
        assertThat(baselineCurrencies.size()).isGreaterThanOrEqualTo(11);

        // 2. First read for tenant 2 auto-derives all 6 master data tables from platform baseline
        List<Map<String, Object>> t1FuncTypes = service.listFunctionTypes(tenantActor, null, null, false, null, null, null);
        assertThat(t1FuncTypes).hasSize(11);

        List<Map<String, Object>> usTaxIds = service.listTaxIdTypes(tenantActor, null, "US", false, null, null, null, null);
        assertThat(usTaxIds).isNotEmpty();
        assertThat(usTaxIds.getFirst().get("code")).isEqualTo("US_EIN");

        List<Map<String, Object>> usIndustries = service.listIndustries(tenantActor, null, "US", false, null, null, null, null, null);
        assertThat(usIndustries).isNotEmpty();
        assertThat(usIndustries.getFirst().get("standardName")).isEqualTo("NAICS 2022");

        // Verify tree parent_id remapping in ts_admin_region for tenant 2
        List<Map<String, Object>> pudong = service.listAdminRegions(tenantActor, null, "CN", null, "CN-310115", null, null);
        assertThat(pudong).hasSize(1);
        assertThat(pudong.getFirst().get("parentName")).isEqualTo("上海市");

        // 3. Super-admin adds new currency to platform baseline
        Map<String, Object> created = service.createCurrency(superActor, "PLATFORM", Map.of(
                "code", "MYR",
                "name", "马来西亚林吉特",
                "nameEn", "Malaysian Ringgit",
                "symbol", "RM",
                "decimalPlaces", 2,
                "sortOrder", 120
        ));
        assertThat(created.get("code")).isEqualTo("MYR");

        // 4. Tenant 2 syncs missing items from baseline without losing existing rows
        Map<String, Object> syncRes = service.syncFromBaseline(tenantActor, "currencies");
        assertThat(syncRes.get("totalSynced")).isEqualTo(1);
        assertThat(service.listCurrencies(tenantActor, null, "MYR", null, null)).hasSize(1);

        // 5. RabbitMQ Fanout consumer derives master data for brand-new tenant 99
        consumer.onTenantBootstrap("""
                {
                  "eventId": "tboot-test-99",
                  "tenant": { "tenantId": 99, "tenantCode": "atlas" },
                  "operator": { "userId": 1001 }
                }
                """);
        TianshuModelingActor atlasActor = new TianshuModelingActor(99L, "atlas", false, 1099L, "atlas-admin");
        assertThat(service.listCurrencies(atlasActor, null, "MYR", null, null)).hasSize(1);
        assertThat(service.listFunctionTypes(atlasActor, null, null, false, null, null, null)).hasSize(11);
        assertThat(service.listAdminRegions(atlasActor, null, "CN", null, "CN-310115", null, null)
                .getFirst().get("parentName")).isEqualTo("上海市");
    }
}
