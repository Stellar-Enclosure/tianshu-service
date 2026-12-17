package top.egon.cola.component.tianshu.admin.service.metadata;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import top.egon.cola.component.tianshu.admin.config.DdcShardingSchemaMetadataLoader;
import top.egon.cola.component.tianshu.admin.model.bo.DdcAppBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcBizBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcEnvBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceEnvAppBindingBO;
import top.egon.cola.component.tianshu.admin.repository.DdcAppRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcBizRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcEnvRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceEnvAppBindingRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceRepository;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantAdminProperties;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantBindingDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextDTO;
import top.egon.cola.component.tianshu.admin.security.tenancy.DdcTenantContextExecutor;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ensures canonical platform business domains (ziwei, tianshi), standard environments,
 * registered applications, and default namespace/scope bindings are provisioned per tenant,
 * eliminating manual namespace and scope-binding setup in the console.
 */
@Slf4j
@Component("ddcDefaultScopeProvisioner")
@RequiredArgsConstructor
public class DdcDefaultScopeProvisioner implements SmartInitializingSingleton {

    public static final String DEFAULT_NAMESPACE_CODE = "default";

    private record BizSeed(String code, String name, String description) { }
    private record EnvSeed(String code, String description, int sortOrder) { }
    private record AppSeed(String bizCode, String appCode, String appName, String description) { }

    private static final List<BizSeed> CANONICAL_BIZS = List.of(
            new BizSeed("ziwei", "紫微", "紫微核心治理与技术底座域"),
            new BizSeed("tianshi", "天市", "天市 C 端产品与商业经营域")
    );

    private static final List<EnvSeed> CANONICAL_ENVS = List.of(
            new EnvSeed("dev", "开发环境", 10),
            new EnvSeed("test", "测试环境", 20),
            new EnvSeed("staging", "预发环境", 30),
            new EnvSeed("prod", "生产环境", 40)
    );

    private static final List<AppSeed> CANONICAL_APPS = List.of(
            new AppSeed("ziwei", "tianquan", "天权 · 身份与权限治理", "统一身份认证、组织员工目录、OAuth2/OIDC 与 RBAC3 授权中心"),
            new AppSeed("ziwei", "tianshu", "天枢 · 元数据与智能体配置", "系统元数据、企业建模主数据、国际化文案与智能体资产注册中心"),
            new AppSeed("ziwei", "yuheng", "玉衡 · API 网关", "应用接入、租户路由发布、OpenAPI、MCP 与模型网关"),
            new AppSeed("ziwei", "yaoguang", "瑶光 · 知识库与 Wiki", "企业知识库、文档向量检索问答与协同 Wiki"),
            new AppSeed("ziwei", "tianji", "天机 · 流程编排", "业务流程引擎、审批任务与智能体编排中心"),
            new AppSeed("ziwei", "tianxuan", "天璇 · 云原生运维与运行治理", "Kubernetes 运行控制台、动态配置发布与动态线程池治理"),
            new AppSeed("tianshi", "zongren", "宗人 · C 端用户与认证中心", "天市经营域 C 端用户目录、消费端应用接入与多设备会话治理"),
            new AppSeed("tianshi", "bodu", "帛度 · 会员与权益配额中心", "天市经营域 C 端会员套餐、权益定义、订阅发放与配额账本"),
            new AppSeed("tianshi", "liesi", "列肆 · 活动与营销中心", "天市经营域 C 端营销活动、兑换码批次与邀请裂变奖励")
    );

    private final ObjectProvider<DdcShardingSchemaMetadataLoader> schemaLoaderProvider;
    private final ObjectProvider<DdcTenantAdminProperties> tenantPropertiesProvider;
    private final ObjectProvider<DdcTenantContextExecutor> tenantContextExecutorProvider;
    @Qualifier("ddcBizRepository")
    private final ObjectProvider<DdcBizRepository> bizRepositoryProvider;
    @Qualifier("ddcEnvRepository")
    private final ObjectProvider<DdcEnvRepository> envRepositoryProvider;
    @Qualifier("ddcNamespaceRepository")
    private final ObjectProvider<DdcNamespaceRepository> namespaceRepositoryProvider;
    @Qualifier("ddcAppRepository")
    private final ObjectProvider<DdcAppRepository> appRepositoryProvider;
    @Qualifier("ddcNamespaceEnvAppBindingRepository")
    private final ObjectProvider<DdcNamespaceEnvAppBindingRepository> bindingRepositoryProvider;
    @Qualifier("ddcScopeGate")
    private final ObjectProvider<DdcScopeGate> scopeGateProvider;

    private final Set<Long> initializedTenants = ConcurrentHashMap.newKeySet();

    @org.springframework.beans.factory.annotation.Value("${egon.cola.component.tianshu.admin.catalog-bootstrap.enabled:true}")
    private boolean catalogBootstrapEnabled = true;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties tianquanAuthProperties;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient tianquanClientCredentials;

    @Override
    public void afterSingletonsInstantiated() {
        if (!catalogBootstrapEnabled) {
            return;
        }
        // Touch schema loader first so ShardingSphere metadata is ready before startup seeding.
        schemaLoaderProvider.getIfAvailable();
        DdcTenantContextExecutor executor = tenantContextExecutorProvider.getIfAvailable();
        if (executor == null || bizRepositoryProvider.getIfAvailable() == null) {
            return;
        }
        Set<Long> startupTenants = new LinkedHashSet<>();
        startupTenants.add(1L);
        DdcTenantAdminProperties props = tenantPropertiesProvider.getIfAvailable();
        if (props != null && props.getBindings() != null) {
            for (DdcTenantBindingDTO binding : props.getBindings()) {
                if (binding != null && binding.isEnabled() && binding.getTenantId() != null && binding.getTenantId() > 0) {
                    startupTenants.add(binding.getTenantId());
                }
            }
        }
        for (Long tenantId : startupTenants) {
            try (DdcTenantContextExecutor.Scope ignored = executor.bind(
                    new DdcTenantContextDTO(tenantId, Long.toString(tenantId), "system:catalog-bootstrap"))) {
                ensureCurrentTenantCatalogSeeded(tenantId);
            } catch (Exception ex) {
                log.warn("Skipped startup Tianshu catalog seed for tenantId={}: {}", tenantId, ex.getMessage());
            }
        }
    }

    /** Idempotently seeds canonical domains, envs, apps, and default bindings once per tenant in the active tenant context. */
    public void ensureCurrentTenantCatalogSeeded(Long tenantId) {
        if (!catalogBootstrapEnabled || tenantId == null || tenantId <= 0 || initializedTenants.contains(tenantId)) {
            return;
        }
        DdcBizRepository bizRepo = bizRepositoryProvider.getIfAvailable();
        DdcEnvRepository envRepo = envRepositoryProvider.getIfAvailable();
        DdcNamespaceRepository nsRepo = namespaceRepositoryProvider.getIfAvailable();
        DdcAppRepository appRepo = appRepositoryProvider.getIfAvailable();
        DdcNamespaceEnvAppBindingRepository bindingRepo = bindingRepositoryProvider.getIfAvailable();
        if (bizRepo == null || envRepo == null || nsRepo == null || appRepo == null || bindingRepo == null) {
            return;
        }
        synchronized (this) {
            if (initializedTenants.contains(tenantId)) {
                return;
            }
            LocalDateTime now = LocalDateTime.now();
            for (BizSeed seed : CANONICAL_BIZS) {
                if (bizRepo.findByBizCode(seed.code()).isEmpty()) {
                    bizRepo.insert(DdcBizBO.builder()
                            .bizCode(seed.code())
                            .bizName(seed.name())
                            .description(seed.description())
                            .enabled(true)
                            .createdAt(now)
                            .updatedAt(now)
                            .build());
                }
            }
            for (EnvSeed seed : CANONICAL_ENVS) {
                if (envRepo.findByEnvCode(seed.code()).isEmpty()) {
                    envRepo.insert(DdcEnvBO.builder()
                            .envCode(seed.code())
                            .description(seed.description())
                            .sortOrder(seed.sortOrder())
                            .enabled(true)
                            .createdAt(now)
                            .updatedAt(now)
                            .build());
                }
            }
            for (AppSeed seed : CANONICAL_APPS) {
                if (bizRepo.findByBizCode(seed.bizCode()).isPresent()
                        && appRepo.findByBizCodeAndAppCode(seed.bizCode(), seed.appCode()).isEmpty()
                        && !appRepo.existsByAppCode(seed.appCode())) {
                    appRepo.insert(DdcAppBO.builder()
                            .bizCode(seed.bizCode())
                            .appCode(seed.appCode())
                            .appName(seed.appName())
                            .owner("platform")
                            .description(seed.description())
                            .enabled(true)
                            .createdAt(now)
                            .updatedAt(now)
                            .build());
                }
            }
            syncDynamicAppsFromTianquan(bizRepo, appRepo, now);
            List<DdcEnvBO> activeEnvs = envRepo.findAllByOrderBySortOrderAsc().stream()
                    .filter(e -> Boolean.TRUE.equals(e.getEnabled()))
                    .toList();
            for (DdcBizBO biz : bizRepo.list(null, true)) {
                DdcNamespaceBO defaultNs = ensureNamespace(nsRepo, biz.getBizCode(), DEFAULT_NAMESPACE_CODE, now);
                for (DdcAppBO app : appRepo.findByBizCode(biz.getBizCode())) {
                    if (!Boolean.TRUE.equals(app.getEnabled())) {
                        continue;
                    }
                    for (DdcEnvBO env : activeEnvs) {
                        ensureBinding(bindingRepo, defaultNs.getId(), env.getEnvCode(), app.getId(), now);
                    }
                }
            }
            initializedTenants.add(tenantId);
            log.info("Ensured Tianshu canonical domains, apps, and default scope bindings for tenantId={}", tenantId);
        }
    }

    /**
     * Ensures the target namespace (defaulting to {@code default}) and {@code (namespace, env, app)} binding exist
     * whenever {@code biz}, {@code app}, and {@code env} exist and are enabled in the current tenant.
     */
    public void ensureScopeBindingReady(String bizCode, String namespaceCode, String envCode, String appCode) {
        if (isBlank(bizCode) || isBlank(envCode) || isBlank(appCode)) {
            return;
        }
        DdcBizRepository bizRepo = bizRepositoryProvider.getIfAvailable();
        DdcEnvRepository envRepo = envRepositoryProvider.getIfAvailable();
        DdcNamespaceRepository nsRepo = namespaceRepositoryProvider.getIfAvailable();
        DdcAppRepository appRepo = appRepositoryProvider.getIfAvailable();
        DdcNamespaceEnvAppBindingRepository bindingRepo = bindingRepositoryProvider.getIfAvailable();
        if (bizRepo == null || envRepo == null || nsRepo == null || appRepo == null || bindingRepo == null) {
            return;
        }
        String targetBiz = bizCode.trim();
        String targetNs = isBlank(namespaceCode) ? DEFAULT_NAMESPACE_CODE : namespaceCode.trim();
        String targetEnv = envCode.trim();
        String targetApp = appCode.trim();

        Optional<DdcBizBO> biz = bizRepo.findByBizCode(targetBiz).filter(b -> Boolean.TRUE.equals(b.getEnabled()));
        Optional<DdcAppBO> app = appRepo.findByBizCodeAndAppCode(targetBiz, targetApp)
                .filter(a -> Boolean.TRUE.equals(a.getEnabled()));
        Optional<DdcEnvBO> env = envRepo.findByEnvCode(targetEnv).filter(e -> Boolean.TRUE.equals(e.getEnabled()));
        if (biz.isEmpty() || app.isEmpty() || env.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        DdcNamespaceBO ns = ensureNamespace(nsRepo, targetBiz, targetNs, now);
        ensureBinding(bindingRepo, ns.getId(), targetEnv, app.get().getId(), now);
        DdcScopeGate gate = scopeGateProvider.getIfAvailable();
        if (gate != null) {
            gate.invalidate("namespace:" + targetBiz + ":" + targetNs);
        }
    }

    private DdcNamespaceBO ensureNamespace(
            DdcNamespaceRepository nsRepo, String bizCode, String namespaceCode, LocalDateTime now) {
        Optional<DdcNamespaceBO> existing = nsRepo.findByBizCodeAndNamespaceCode(bizCode, namespaceCode);
        if (existing.isPresent()) {
            return existing.get();
        }
        return nsRepo.insert(DdcNamespaceBO.builder()
                .bizCode(bizCode)
                .namespaceCode(namespaceCode)
                .namespace(DEFAULT_NAMESPACE_CODE.equals(namespaceCode) ? "默认空间" : namespaceCode)
                .description("系统自动维护的默认作用域空间")
                .enabled(true)
                .createdAt(now)
                .updatedAt(now)
                .build());
    }

    private void ensureBinding(
            DdcNamespaceEnvAppBindingRepository bindingRepo, Long namespaceId, String envCode, Long appId, LocalDateTime now) {
        if (namespaceId == null || appId == null) {
            return;
        }
        if (!bindingRepo.existsByNamespaceIdAndEnvCodeAndAppId(namespaceId, envCode, appId)) {
            bindingRepo.insert(DdcNamespaceEnvAppBindingBO.builder()
                    .namespaceId(namespaceId)
                    .envCode(envCode)
                    .appId(appId)
                    .enabled(true)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }
    }

    private void syncDynamicAppsFromTianquan(DdcBizRepository bizRepo, DdcAppRepository appRepo, LocalDateTime now) {
        if (tianquanAuthProperties == null || !tianquanAuthProperties.isEnabled() || tianquanClientCredentials == null
                || isBlank(tianquanAuthProperties.getClient().getClientId())) {
            return;
        }
        try {
            String token = tianquanClientCredentials.getAccessToken(
                    tianquanAuthProperties.getAudience(), java.util.List.of("iam:read"));
            if (isBlank(token)) {
                return;
            }
            String url = tianquanAuthProperties.resolveBaseUrl() + "/api/v1/tianquan/catalog/apps";
            java.net.http.HttpClient client = top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier
                    .buildHttpClient(tianquanAuthProperties.getTrustCertPath());
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                    .timeout(java.time.Duration.ofSeconds(3))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            java.net.http.HttpResponse<String> resp = client.send(
                    req, java.net.http.HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
            if (resp.statusCode() != 200 || isBlank(resp.body())) {
                return;
            }
            com.fasterxml.jackson.databind.JsonNode root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(resp.body());
            com.fasterxml.jackson.databind.JsonNode data = root.path("data");
            if (!data.isArray()) {
                return;
            }
            for (com.fasterxml.jackson.databind.JsonNode item : data) {
                String appCode = item.path("appCode").asText("").trim();
                String appName = item.path("appName").asText(appCode).trim();
                String domain = item.path("domainName").asText("ziwei").trim();
                if (isBlank(appCode) || isBlank(domain)) {
                    continue;
                }
                if (bizRepo.findByBizCode(domain).isEmpty()) {
                    bizRepo.insert(DdcBizBO.builder()
                            .bizCode(domain)
                            .bizName("tianshi".equals(domain) ? "天市" : ("ziwei".equals(domain) ? "紫微" : domain))
                            .description("同步自天权应用目录的业务域")
                            .enabled(true)
                            .createdAt(now)
                            .updatedAt(now)
                            .build());
                }
                if (!appRepo.existsByAppCode(appCode)) {
                    appRepo.insert(DdcAppBO.builder()
                            .bizCode(domain)
                            .appCode(appCode)
                            .appName(isBlank(appName) ? appCode : appName)
                            .owner("platform")
                            .description("同步自天权应用目录")
                            .enabled(true)
                            .createdAt(now)
                            .updatedAt(now)
                            .build());
                }
            }
        } catch (Exception ex) {
            log.debug("Optional dynamic app sync from Tianquan skipped: {}", ex.getMessage());
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
