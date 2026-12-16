package top.egon.cola.component.tianshu.admin.datascope;

import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.mapping.SqlSource;
import org.apache.ibatis.session.Configuration;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.slf4j.MDC;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.component.common.mybatis.datascope.EgonColaDataScopeContext;
import top.egon.cola.component.common.mybatis.interceptor.EgonColaDataScopeInnerInterceptor;
import top.egon.cola.component.tianshu.admin.config.DdcGlobalExceptionHandler;
import top.egon.cola.component.tianshu.admin.controller.config.DdcConfigController;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigVO;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingActor;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingActorResolver;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingController;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingSchemaInitializer;
import top.egon.cola.component.tianshu.admin.modeling.TianshuModelingService;
import top.egon.cola.component.tianshu.admin.security.management.TianshuTianquanSessionBridgeFilter;
import top.egon.cola.component.tianshu.admin.service.config.DdcConfigService;
import top.egon.cola.component.tianshu.admin.service.publish.DdcPublishService;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthAutoConfiguration;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeAccessDeniedException;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies unified Tianquan RBAC3 DataScope integration in Tianshu:
 * <ul>
 *   <li>Enterprise Modeling JDBC SQL filtering (DEPT_AND_SUB / SELF / ALL / baseline) + create stamping + write guard</li>
 *   <li>MP-SDJ {@link EgonColaDataScopeInnerInterceptor} AST rewriting bridged from {@link TianquanDataScopeContext}</li>
 *   <li>{@code @TianquanDataScope} AOP menu/action HTTP 403 enforcement on Config &amp; Modeling controllers</li>
 *   <li>{@link TianshuTianquanSessionBridgeFilter} actor DataScope binding</li>
 * </ul>
 */
class TianshuDataScopeIntegrationTest {

    private JdbcTemplate jdbc;
    private TianshuModelingService modelingService;

    @BeforeEach
    void setUp() {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:ts_ds_" + System.nanoTime() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        this.jdbc = new JdbcTemplate(ds);
        TianshuModelingSchemaInitializer initializer = new TianshuModelingSchemaInitializer(jdbc, true);
        initializer.initializeSchema();
        // Verify DDL migration is idempotent across re-runs
        initializer.initializeSchema();
        this.modelingService = new TianshuModelingService(jdbc);
    }

    @AfterEach
    void tearDown() {
        TianquanDataScopeContext.clear();
        EgonColaDataScopeContext.clear();
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void modelingEnforcesDeptAndSubSelfAllAndWriteGuardsWhileLeavingBaselineUntouched() {
        TianshuModelingActor aliceActor = new TianshuModelingActor(2L, "test1", false, 101L, "alice", Set.of("tianshu"));
        TianshuModelingActor bobActor = new TianshuModelingActor(2L, "test1", false, 102L, "bob", Set.of("tianshu"));
        TianshuModelingActor charlieActor = new TianshuModelingActor(2L, "test1", false, 103L, "charlie", Set.of("tianshu"));
        TianshuModelingActor superActor = new TianshuModelingActor(1L, "control", true, 1L, "admin", Set.of("tianshu"));

        TianquanCompiledScopeVO dept100AndSub = TianquanCompiledScopeVO.of("DEPT_AND_SUB", false, false, List.of(), List.of(100L, 101L));
        TianquanCompiledScopeVO dept200Scope = TianquanCompiledScopeVO.of("DEPT", false, false, List.of(), List.of(200L));
        TianquanCompiledScopeVO selfScope = TianquanCompiledScopeVO.selfScope();
        TianquanCompiledScopeVO allScope = TianquanCompiledScopeVO.allScope();

        TianquanMeDataScopeVO aliceDs = actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianshu.page.modeling.currencies", dept100AndSub),
                Set.of("tianshu:currency:create", "tianshu:currency:edit", "tianshu:currency:delete"));
        TianquanMeDataScopeVO bobDs = actorVo(2L, "test1", false, 102L, "bob", 10L, 101L,
                Map.of("tianshu.page.modeling.currencies", selfScope),
                Set.of("tianshu:currency:create", "tianshu:currency:edit", "tianshu:currency:delete"));
        TianquanMeDataScopeVO charlieDs = actorVo(2L, "test1", false, 103L, "charlie", 10L, 200L,
                Map.of("tianshu.page.modeling.currencies", dept200Scope),
                Set.of("tianshu:currency:create", "tianshu:currency:edit", "tianshu:currency:delete"));
        TianquanMeDataScopeVO tenantAllDs = actorVo(2L, "test1", false, 100L, "manager", 10L, 100L,
                Map.of("tianshu.page.modeling.currencies", allScope),
                Set.of("tianshu:currency:create", "tianshu:currency:edit", "tianshu:currency:delete"));

        long aliceRowId;
        try (var ignored = TianquanDataScopeContext.openScope(aliceDs, dept100AndSub, dept100AndSub,
                "tianshu.page.modeling.currencies", "tianshu:currency:create")) {
            Map<String, Object> created = modelingService.createCurrency(aliceActor, null, Map.of(
                    "code", "XAA", "name", "Alice Currency", "symbol", "A$", "decimalPlaces", 2));
            aliceRowId = ((Number) created.get("id")).longValue();
        }
        long bobRowId;
        try (var ignored = TianquanDataScopeContext.openScope(bobDs, selfScope, selfScope,
                "tianshu.page.modeling.currencies", "tianshu:currency:create")) {
            Map<String, Object> created = modelingService.createCurrency(bobActor, null, Map.of(
                    "code", "XBB", "name", "Bob Currency", "symbol", "B$", "decimalPlaces", 2));
            bobRowId = ((Number) created.get("id")).longValue();
        }
        long charlieRowId;
        try (var ignored = TianquanDataScopeContext.openScope(charlieDs, dept200Scope, dept200Scope,
                "tianshu.page.modeling.currencies", "tianshu:currency:create")) {
            Map<String, Object> created = modelingService.createCurrency(charlieActor, null, Map.of(
                    "code", "XCC", "name", "Charlie Currency", "symbol", "C$", "decimalPlaces", 2));
            charlieRowId = ((Number) created.get("id")).longValue();
        }

        // Verify create stamped org_id, dept_id, create_user_id
        Map<String, Object> stamped = jdbc.queryForMap(
                "SELECT org_id, dept_id, create_user_id FROM ts_currency WHERE id = ?", bobRowId);
        assertThat(((Number) stamped.get("org_id")).longValue()).isEqualTo(10L);
        assertThat(((Number) stamped.get("dept_id")).longValue()).isEqualTo(101L);
        assertThat(stamped.get("create_user_id")).isEqualTo("bob");

        // DEPT_AND_SUB (deptIds = [100, 101]): sees XAA and XBB, NOT XCC
        try (var ignored = TianquanDataScopeContext.openScope(aliceDs, dept100AndSub, dept100AndSub,
                "tianshu.page.modeling.currencies", "")) {
            List<String> codes = modelingService.listCurrencies(aliceActor, null, null, null, null)
                    .stream().map(m -> String.valueOf(m.get("code"))).toList();
            assertThat(codes).containsExactlyInAnyOrder("XAA", "XBB");
            assertThat(codes).doesNotContain("XCC", "CNY");

            // Write guard: cannot update or delete Charlie's dept-200 row
            assertThatThrownBy(() -> modelingService.updateCurrency(aliceActor, null, charlieRowId, Map.of(
                    "code", "XCC", "name", "Hijacked", "decimalPlaces", 2)))
                    .isInstanceOf(TianquanDataScopeAccessDeniedException.class);
            assertThatThrownBy(() -> modelingService.deleteCurrency(aliceActor, null, charlieRowId))
                    .isInstanceOf(TianquanDataScopeAccessDeniedException.class);

            // Can update subordinate dept-101 row (Bob's row)
            Map<String, Object> updated = modelingService.updateCurrency(aliceActor, null, bobRowId, Map.of(
                    "code", "XBB", "name", "Bob Currency Updated", "decimalPlaces", 2));
            assertThat(updated.get("name")).isEqualTo("Bob Currency Updated");
        }

        // SELF (bob): sees ONLY XBB; cannot update Alice's row
        try (var ignored = TianquanDataScopeContext.openScope(bobDs, selfScope, selfScope,
                "tianshu.page.modeling.currencies", "")) {
            List<String> codes = modelingService.listCurrencies(bobActor, null, null, null, null)
                    .stream().map(m -> String.valueOf(m.get("code"))).toList();
            assertThat(codes).containsExactly("XBB");

            assertThatThrownBy(() -> modelingService.updateCurrency(bobActor, null, aliceRowId, Map.of(
                    "code", "XAA", "name", "Illegal", "decimalPlaces", 2)))
                    .isInstanceOf(TianquanDataScopeAccessDeniedException.class);
            assertThatThrownBy(() -> modelingService.deleteCurrency(bobActor, null, aliceRowId))
                    .isInstanceOf(TianquanDataScopeAccessDeniedException.class);
        }

        // ALL: sees all tenant rows including preset baseline-derived rows
        try (var ignored = TianquanDataScopeContext.openScope(tenantAllDs, allScope, allScope,
                "tianshu.page.modeling.currencies", "")) {
            List<String> codes = modelingService.listCurrencies(aliceActor, null, null, null, null)
                    .stream().map(m -> String.valueOf(m.get("code"))).toList();
            assertThat(codes).contains("CNY", "USD", "XAA", "XBB", "XCC");
        }

        // Baseline scope ("PLATFORM" and "baseline") remains unaffected by tenant DataScope
        try (var ignored = TianquanDataScopeContext.openScope(bobDs, selfScope, selfScope,
                "tianshu.page.modeling.currencies", "")) {
            List<Map<String, Object>> baseline = modelingService.listCurrencies(superActor, "baseline", null, null, null);
            assertThat(baseline.size()).isGreaterThanOrEqualTo(11);
        }
    }

    @Test
    void mpSdjInterceptorRewritesSqlForDeptAndSubSelfAllAndSkipsIgnoredTables() {
        EgonColaMybatisPlusProperties props = new EgonColaMybatisPlusProperties();
        props.getDataScope().setEnabled(true);
        props.getDataScope().setRequireContext(false);
        props.getDataScope().setIgnoredTables(Set.of("ddc_i18n_page", "ddc_list_definition"));
        EgonColaDataScopeInnerInterceptor interceptor = new EgonColaDataScopeInnerInterceptor(props);

        MDC.put(EgonColaTenantIdProvider.DEFAULT_MDC_KEY, "2");
        Configuration configuration = new Configuration();
        MappedStatement configSelect = buildSelectStatement(configuration, "selectConfigs",
                "SELECT id, config_key FROM ddc_config_item WHERE tenant_id = 2 AND deleted_at IS NULL");
        MappedStatement i18nSelect = buildSelectStatement(configuration, "selectI18nPages",
                "SELECT id, page_code FROM ddc_i18n_page WHERE tenant_id = 2");

        TianquanCompiledScopeVO deptAndSub = TianquanCompiledScopeVO.of("DEPT_AND_SUB", false, false, List.of(), List.of(100L, 101L));
        TianquanMeDataScopeVO actor = actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.config.items", deptAndSub), Set.of());

        // DEPT_AND_SUB rewrites managed ddc_config_item, leaves ignored ddc_i18n_page untouched
        try (var ignored = TianquanDataScopeContext.openScope(actor, deptAndSub, deptAndSub,
                "tianxuan.page.config.items", "")) {
            BoundSql managedSql = configSelect.getBoundSql(null);
            interceptor.beforeQuery(null, configSelect, null, null, null, managedSql);
            assertThat(managedSql.getSql()).contains("dept_id IN (100, 101)");
            assertThat(managedSql.getSql()).contains("create_user_id IN");

            BoundSql ignoredSql = i18nSelect.getBoundSql(null);
            String before = ignoredSql.getSql();
            interceptor.beforeQuery(null, i18nSelect, null, null, null, ignoredSql);
            assertThat(ignoredSql.getSql()).isEqualTo(before);
        }

        // SELF restricts to create_user_id only
        TianquanCompiledScopeVO self = TianquanCompiledScopeVO.selfScope();
        try (var ignored = TianquanDataScopeContext.openScope(actor, self, self,
                "tianxuan.page.config.items", "")) {
            BoundSql managedSql = configSelect.getBoundSql(null);
            interceptor.beforeQuery(null, configSelect, null, null, null, managedSql);
            assertThat(managedSql.getSql()).doesNotContain("dept_id IN");
            assertThat(managedSql.getSql()).contains("create_user_id IN");
        }

        // ALL leaves SQL unmodified
        TianquanCompiledScopeVO all = TianquanCompiledScopeVO.allScope();
        try (var ignored = TianquanDataScopeContext.openScope(actor, all, all,
                "tianxuan.page.config.items", "")) {
            BoundSql managedSql = configSelect.getBoundSql(null);
            String original = managedSql.getSql();
            interceptor.beforeQuery(null, configSelect, null, null, null, managedSql);
            assertThat(managedSql.getSql()).isEqualTo(original);
        }
    }

    @Test
    void aopEnforcesConfigAndModelingActionsWithHttp403AndBindsMpSdjScope() throws Exception {
        DdcConfigService configService = Mockito.mock(DdcConfigService.class);
        DdcPublishService publishService = Mockito.mock(DdcPublishService.class);
        AtomicReference<Boolean> mpScopeActiveDuringCreate = new AtomicReference<>(false);
        when(configService.list(any())).thenReturn(List.of());
        when(configService.create(any(), any())).thenAnswer(inv -> {
            var snap = EgonColaDataScopeContext.current();
            mpScopeActiveDuringCreate.set(snap != null && !snap.unscoped()
                    && snap.queryScope().getDeptIds().containsAll(Set.of(100L, 101L)));
            return new DdcConfigVO().setId("cfg-1");
        });

        TianquanAuthProperties authProps = new TianquanAuthProperties();
        authProps.getDataScope().setAppCode("tianshu,tianxuan");

        AtomicReference<TianquanMeDataScopeVO> currentStub = new AtomicReference<>();
        TianquanDataScopeProvider stubProvider = (token, appCode) -> Optional.ofNullable(currentStub.get());

        ObjectProvider<TianquanDataScopeProvider> providerOp = staticProvider(stubProvider);
        ObjectProvider<TianquanAuthProperties> propsOp = staticProvider(authProps);
        var advisor = TianquanAuthAutoConfiguration.tianquanDataScopeAdvisor(providerOp, propsOp);

        DdcConfigController rawConfigController = new DdcConfigController(configService, publishService);
        ProxyFactory configProxyFactory = new ProxyFactory(rawConfigController);
        configProxyFactory.setProxyTargetClass(true);
        configProxyFactory.addAdvisor(advisor);
        DdcConfigController proxiedConfigController = (DdcConfigController) configProxyFactory.getProxy();

        TianshuModelingActorResolver stubResolver = req ->
                new TianshuModelingActor(2L, "test1", false, 101L, "alice", Set.of("tianshu"));
        TianshuModelingController rawModelingController = new TianshuModelingController(modelingService, stubResolver);
        ProxyFactory modelingProxyFactory = new ProxyFactory(rawModelingController);
        modelingProxyFactory.setProxyTargetClass(true);
        modelingProxyFactory.addAdvisor(advisor);
        TianshuModelingController proxiedModelingController = (TianshuModelingController) modelingProxyFactory.getProxy();

        MockMvc mvc = MockMvcBuilders.standaloneSetup(proxiedConfigController, proxiedModelingController)
                .setControllerAdvice(new DdcGlobalExceptionHandler())
                .build();

        TianquanCompiledScopeVO deptAndSub = TianquanCompiledScopeVO.of("DEPT_AND_SUB", false, false, List.of(), List.of(100L, 101L));

        // 1. Missing menu permission -> 403 DATA_SCOPE_MENU_FORBIDDEN
        currentStub.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L, Map.of(), Set.of()));
        mvc.perform(get("/api/v1/tianshu/configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_no_menu"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("DATA_SCOPE_MENU_FORBIDDEN"));

        // 2. Has config menu (DEPT_AND_SUB) but lacks tianxuan:config:write -> 403 DATA_SCOPE_ACTION_FORBIDDEN
        currentStub.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.config.items", deptAndSub), Set.of()));
        mvc.perform(post("/api/v1/tianshu/configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_read_only")
                        .principal(new TestingAuthenticationToken("alice", null, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("DATA_SCOPE_ACTION_FORBIDDEN"));

        // 3. Has config menu + tianxuan:config:write -> 200 and MP-SDJ DataScope bridged with deptIds [100, 101]
        currentStub.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.config.items", deptAndSub), Set.of("tianxuan:config:write")));
        mvc.perform(post("/api/v1/tianshu/configs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_writer")
                        .principal(new TestingAuthenticationToken("alice", null, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        assertThat(mpScopeActiveDuringCreate.get()).isTrue();

        // 4. Writer without publish action calling /publish -> 403 DATA_SCOPE_ACTION_FORBIDDEN
        mvc.perform(post("/api/v1/tianshu/configs/cfg-1/publish")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_writer")
                        .principal(new TestingAuthenticationToken("alice", null, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("DATA_SCOPE_ACTION_FORBIDDEN"));

        // 5. Modeling: currency read-only user attempting POST /currencies -> 403 DATA_SCOPE_ACTION_FORBIDDEN
        currentStub.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianshu.page.modeling.currencies", deptAndSub), Set.of()));
        mvc.perform(post("/api/v1/tianshu/modeling/currencies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_model_ro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"XZZ\",\"name\":\"Test\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("DATA_SCOPE_ACTION_FORBIDDEN"));

        // 6. Modeling sync-from-baseline: user with industry sync only cannot sync currencies -> 403
        currentStub.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianshu.page.modeling.industries", deptAndSub), Set.of("tianshu:industry:sync")));
        mvc.perform(post("/api/v1/tianshu/modeling/sync-from-baseline")
                        .param("module", "currencies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_ind_sync"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("DATA_SCOPE_ACTION_FORBIDDEN"));
    }

    @Test
    void sessionBridgeFilterBindsAndCleansUpActorDataScopeForOpaqueToken() throws Exception {
        TianquanMeDataScopeVO expected = actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.config.items",
                        TianquanCompiledScopeVO.of("DEPT_AND_SUB", false, false, List.of(), List.of(100L, 101L))),
                Set.of("tianxuan:config:write"));
        TianshuModelingActorResolver resolver = req ->
                new TianshuModelingActor(2L, "test1", false, 101L, "alice", Set.of("tianxuan"));
        AtomicReference<String> requestedAppCode = new AtomicReference<>();
        TianquanDataScopeProvider provider = (token, appCode) -> {
            requestedAppCode.set(appCode);
            return Optional.of(expected);
        };

        TianshuTianquanSessionBridgeFilter filter = new TianshuTianquanSessionBridgeFilter(resolver, null, null, provider);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/tianshu/configs");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer tq_session_token");
        MockHttpServletResponse res = new MockHttpServletResponse();

        AtomicReference<TianquanMeDataScopeVO> observed = new AtomicReference<>();
        AtomicReference<String> observedDeptMdc = new AtomicReference<>();
        filter.doFilter(req, res, (innerReq, innerRes) -> {
            observed.set(TianquanDataScopeContext.currentActor());
            observedDeptMdc.set(MDC.get(TianquanDataScopeContext.MDC_DEPT_ID));
        });

        assertThat(res.getStatus()).isEqualTo(200);
        assertThat(requestedAppCode.get()).isEqualTo("tianshu,tianxuan");
        assertThat(observed.get()).isEqualTo(expected);
        assertThat(observedDeptMdc.get()).isEqualTo("100");
        assertThat(TianquanDataScopeContext.currentActor()).isNull();
    }

    private static TianquanMeDataScopeVO actorVo(
            long tenantId,
            String tenantCode,
            boolean superAdmin,
            Long userId,
            String username,
            Long orgId,
            Long deptId,
            Map<String, TianquanCompiledScopeVO> menuScopes,
            Set<String> actionCodes
    ) {
        return new TianquanMeDataScopeVO(
                tenantId,
                tenantCode,
                superAdmin,
                false,
                userId,
                userId,
                username,
                username,
                orgId,
                deptId,
                List.of(),
                List.of(),
                List.of(),
                Set.of("DEPT_USER"),
                Set.of("tianshu", "tianxuan"),
                menuScopes.keySet(),
                actionCodes,
                menuScopes,
                Map.of()
        );
    }

    private static MappedStatement buildSelectStatement(Configuration configuration, String id, String sql) {
        SqlSource sqlSource = parameterObject -> new BoundSql(configuration, sql, List.of(), parameterObject);
        return new MappedStatement.Builder(configuration, "test." + id, sqlSource, SqlCommandType.SELECT).build();
    }

    private static <T> ObjectProvider<T> staticProvider(T instance) {
        return new ObjectProvider<>() {
            @Override
            public T getObject() {
                return instance;
            }

            @Override
            public T getObject(Object... args) {
                return instance;
            }

            @Override
            public T getIfAvailable() {
                return instance;
            }

            @Override
            public T getIfUnique() {
                return instance;
            }
        };
    }
}
