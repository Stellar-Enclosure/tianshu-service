# Phase 3 租户入口 config-publisher 装配计划

主代理已批准装配与普通管理进程消费隔离。RED 基线为天枢 `7f71259`。契约 §4.2 要求 `tianshu.tenant-ingress.v1` 经现有 Transactional Outbox 交付，编排器接收事件后重读当前 desired。实施边界是 `config-publisher` 的启用态依赖和管理进程的 Outbox 认领范围。

| 要求 | 验收行为 |
| --- | --- |
| WORKER-01 | 仅 Publisher 显式导入轻量装配类。默认或显式关闭 provisioning 时没有租户入口处理器和 SERVICE 客户端，已有本地发布处理器仍可解析原通道。 |
| WORKER-02 | 开启时，实际 Publisher 上下文中的组件 Outbox DeliveryHandlerRegistry 对 `tianshu.tenant-ingress.v1` 正好注册一个处理器。数据库 Mapper 复用现有 SqlSessionTemplate，编排器复用已有短 LOCAL 事务与 UTC Clock。 |
| WORKER-03 | 使用守柄 starter 的 projected registrations、已有传输绑定和 SERVICE 授权客户端。启动仅验证本地注册和绑定。缺少投影、权限绑定或固定发行方不一致时启动明确失败。 |
| WORKER-04 | 编排器连接文档解析、材料读取、所有者回执及外部调用。现有配置发布 HTTP 服务未进入 worker 的持久化闭环。本次装配沿用 Outbox 事务外的交付边界。 |
| WORKER-05 | Admin 的完整 registry 能校验本通道，实际认领只看业务通道。精确排除既有原生发布和租户入口通道。 |

## 文件与验证顺序

| 顺序 | 文件 | 行为 |
| --- | --- | --- |
| 1 | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcTenantIngressWorkerApplicationTest.java` | 增加实际 Publisher 启动根的元数据测试。缺少 Worker 按条件装配应产生 RED。随后在同一文件中验证本地 PostgreSQL 的功能开关、准确通道、实例依赖和失败路径。 |
| 1 | Admin 测试根下 `config/DdcAdminOutboxDispatchConfigurationTest.java` | 完整生产者 registry 增加测试入口处理器，期望 Admin 实际 claimDue 通道集合中没有入口通道，RED 应看到误认领。 |
| 2 | Admin 源码根下 `config/DdcTenantIngressWorkerConfiguration.java` | 承接现有 `egon.cola.component.tianshu.tenant-ingress.provisioning.enabled` 条件。导入现有 schema、解析器、所有者组件配置、管理仓储、材料读取器、编排服务和处理器。用 Publisher 既有 SqlSessionTemplate 显式注册管理 Mapper，固定三种生成的 MapStruct 转换器名称。 |
| 3 | Admin 源码根下 `config/DdcConfigWorkerApplicationConfiguration.java` | 仅修改 Publisher 的 Import 列表。已有 PersistenceApplication auto-configuration 白名单和 Observer 不调整。 |
| 3 | Admin 源码根下 `config/DdcAdminOutboxDispatchConfiguration.java` | 通过既有事件 CHANNEL 常量将入口加入 Admin 认领排除集合，完整 registry 仍用于入队校验。 |

Admin 源码根为 `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin`，测试根使用同模块 `src/test/java`。本计划无 DDL、POM、部署资源、数据源、凭证内容或新消息通道改动。依赖由 intake、管理持久化、所有者材料与编排提交提供。

## 复用与事务

- 使用部署现有守柄服务客户端、投影、传输和 authority 配置。用 `ProjectedClientRegistrationRepository` 读取受管凭证，调用 `IdpStarterAutoConfiguration.idpOAuth2AuthorizedClientManager` 创建既有授权管理器，再调用 `IdpServiceOAuth2Client.createConfigured`。使用两端已配置的登记项和固定 issuer，在启动时仅调用本地 `authorizationKey` 校验。避免引入守柄入站资源服务器装配。
- 复用 `ddcNativeRolloutTransactionTemplate`，由编排器明确区分主库锁定/CAS 与远端步骤。现有 Outbox dispatcher 负责认领、交付、重试和死信。测试检查控件装配与注册，编排器的事务边界测试覆盖实际调用端口执行时无事务。
- 所有新增配置沿用同一个 provisioning 开关和既有守柄键。启动开关缺省继续为关闭。开启前运营配置需提供真实投影、精确 owner endpoints 以及已完成的天枢迁移历史。失败恢复可保持功能关闭并保留持久 desired 和消息。

## 执行门槛

使用 Java 25、本地缓存依赖及独立 checkout。通过本地 PostgreSQL 18.3 受管 schema 和投影文件启动真实 Publisher 的启用与禁用上下文。验证关闭、启用并注册准确 Outbox 通道、缺失投影及发行方不一致时拒绝、Observer 与 Admin 扫描和认领边界。测试经组件 Transactional Outbox 提交一条无当前 desired 的有效事件，观察真实处理器读取主库并完成技术交付。验证 `DdcConfigWorkerApplicationTest`、`DdcAdminOutboxDispatchConfigurationTest` 与编排测试。核对 17 项 Manual Check、10 项 Literal Rule、精确路径和 `git diff --check` 后提交 `feat(tianshu): wire tenant ingress config publisher worker`。

## 执行复核

- 最终编译基线为编排提交 `38b4103`。在隔离 checkout 启用 `TIANSHU_TENANT_INGRESS_WORKER_PG_TEST` 并提供符合测试名约束的 loopback JDBC URL。
- 聚焦命令为 `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressWorkerApplicationTest,DdcAdminOutboxDispatchConfigurationTest,DdcConfigWorkerApplicationTest,DdcTenantIngressProvisioningServiceTest,DdcTenantIngressDeliveryHandlerTest -Dsurefire.failIfNoSpecifiedTests=false clean test`。
- RED 在 `7f71259` 上执行两个测试类。基线共 4 项、2 项预期失败，分别命中 Publisher 缺少装配导入与 Admin 认领入口通道。
- 真实 Publisher 的测试配置使用与应用相同的 Mapper 路径和部署使用的 Outbox 队列路由。Fixture 从空 loopback PRIMARY 运行受管迁移，为本地 OAuth 配置提供测试专用投影，Kubernetes 目标指向 loopback。测试沿用既有真实库 fixture 的 1 秒 Outbox 状态机执行预算，以覆盖 JVM 冷启动。缺失投影和发行方不符的两次启动都按约定拒绝。
- 启用完整装配后，现有 poller 在运行，入口 handler 归属正确通道。真实 Outbox wakeup 经过固定 owner 解析和本地主库重读，状态达到 `SUCCEEDED`。这条测试消息对应空 fixture 的缺失 head，业务任务未发生状态推进。编排器的外部调用验证由独立编排测试承担。
- 对 `38b4103` 加入六条候选路径进行干净构建，39 项通过，零失败、零错误、零跳过。25 项覆盖 worker 和 Admin，14 项覆盖编排和消息处理。编排测试断言 owner 调用发生在 SQL 事务外，PREPARED 提示入队发生在本地写事务内。
- T08 验证使用的 Admin dispatcher 与候选的 SHA-256 相同，为 `0110d0400219f7feddc7dfdf89ff57e4a0b285872fced4a38dcd114f49c30a05`。临时 checkout 与 PostgreSQL 数据仅用于本地验证。

### Manual Checks

| 检查 | 判定 | 依据 |
| --- | --- | --- |
| MC-ARCH-001 | PASS | 保留 Admin 三层和两个明确定义的轻量 worker roots。扫描测试覆盖普通 Admin。 |
| MC-REUSE-001 | PASS | 使用 Shoubing projected credentials、现有 Manager 工厂、Outbox 注册和已有 LOCAL TM。 |
| MC-DEP-001 | PASS | 候选六条路径中无 POM。集成测试沿用模块既有 Awaitility。 |
| MC-NAME-001 | PASS | 装配类、Mapper、转换器和 Bean 均沿用已有职责命名。 |
| MC-VALID-001 | PASS | 已有 endpoint 属性校验、Spring Binder 严格绑定与本地凭证校验。测试覆盖负向绑定和真实启用。 |
| MC-MODEL-001 | N/A | 装配路径未新建数据载体或持久化实体。 |
| MC-CONVERT-001 | PASS | Worker 实例化已有三种 MapStruct BaseForwardConverter 拓展，真实上下文验证限定 Bean。 |
| MC-LOG-001 | PASS | Worker 与 Admin 使用 Slf4j，记录启用事实和通道数量，无凭证或消息体字段。 |
| MC-BEAN-001 | PASS | 显式 Bean 名及限定注入，实际启动验证作用域。 |
| MC-UTIL-001 | PASS | 复用 JDK、Spring 及既有 Starter API，未加入自写凭证解析。 |
| MC-JSON-001 | PASS | 使用现有 `jacksonObjectMapper` 与投影仓储，真实消息体经现有 Outbox codec 验证。 |
| MC-TIME-001 | PASS | 复用 UTC 发布 Clock，fixture 事件使用 Instant，保留既有短事务配置。 |
| MC-CONFIG-001 | PASS | 同一 provisioning 键控制 worker 注册，复用现有守柄属性，不添加 profile 专属键。 |
| MC-PATTERN-001 | PASS | 通过现有 Handler SPI 与 lite imports 注册工作职责。 |
| MC-SCOPE-001 | PASS | 限定两类启动装配、Admin 通道限制、两份测试及本计划。 |
| MC-TEST-001 | PASS | RED 精确复现两处缺口，真实 PostgreSQL 上下文与事件交付通过。 |
| MC-BLOCKER-001 | PASS | 真实 handler 和编排器参与集成，临时开发替身已移出测试 checkout。 |

### Literal Rules

| 规则 | 判定 | 依据 |
| --- | --- | --- |
| Rule 1 | PASS | 类名对应 Spring Configuration、现有 Mapper/Repository、测试角色。 |
| Rule 2 | PASS | 启用态校验配置及绑定，控制 owner 由已校验的配置类提供，消息验证归 handler。 |
| Rule 3 | PASS | 复用 Egon 和 MapStruct 三种单向转换，无新增数据类或手工表示转换。 |
| Rule 4 | PASS | 通过命名 Bean factories 与 Qualifier 接入，Slf4j 输出不含机密。 |
| Rule 5 | PASS | 未引入工具依赖，复用 SDK 和已有测试工具。 |
| Rule 6 | PASS | 事件仍由组件 Jackson 序列化，实际 PostgreSQL 交付证实兼容。 |
| Rule 7 | PASS | 复用公共配置与工作负载现有开关，无新增 profile 键。 |
| Rule 9 | PASS | 条件装配限定变化点，给原有消息 SPI 注册单一合适的处理器。 |
| Rule 10 | PASS | Clock 与 Instant 继续提供同一 UTC 时间语义，无日期库变更。 |
| Rule 11 | PASS | 既有三层结构、MP Mapper、同一个数据库和事务管理器、组件 Outbox 均通过模块验证。 |
