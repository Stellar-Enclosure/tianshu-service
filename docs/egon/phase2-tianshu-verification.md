# 天枢租户入口 Phase 2 验证记录

| 项目 | 证据 |
| --- | --- |
| 验证日期 | 2026-12-02 America/Los_Angeles |
| 天枢候选基线 | `tianshu-service` 的 `dev` 分支，修改前 `HEAD=6782581`。验证时交付文件留在工作树，待集成提交。 |
| 生效契约 | `tenant-ingress-phase0-v1 + phase2-compat-v1`，采用 §1.1、§3、§4、§5 和 T07。 [主契约](../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) · [路由契约](../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/routes.md) |
| 协同执行记录 | [Phase 2 集成计划（模板版本 6）](../../../platform-deploy/docs/egon/plans/2026-12-02-04-18-tenant-ingress-phase2-integration.md) |
| 交付范围 | 天枢专用连接器、公开配置读取、SERVICE 租约 feed、PRIMARY 权威读取、受管拓扑升级和独立预加载状态。正式开通、YAML 发布和路由切换留在后继阶段。 |

## 路径与可观察行为

| 契约 | 实现入口 | 本机证据 |
| --- | --- | --- |
| §3 专用传输 | `DdcTenantIngressConfiguration.connector` 在 Tomcat Engine 首位捕获实际连接器、原始 Host 和 socket peer。启用时要求 Spring Boot 绑定的 `ForwardHeadersStrategy.NONE`，并拒绝既有 `RemoteIpValve`。 | `DdcTenantIngressConnectorTest` 验证缺省、NATIVE、FRAMEWORK、已有 Valve 及正常启用。旧端口拒绝见 HTTP 测试。 |
| §4.1 公开脚本 | `DdcTenantIngressConfigController.config` 只消费请求固定的本地快照。GET 返回安全转义的脚本，HEAD 使用同样的状态和头且无正文。 | `DdcTenantIngressHttpTest` 验证双副本同 R 字节一致、错端口、带 query 或 body、缺 R、过期、拒绝路径、无 Cookie 及权威服务零调用。公开路径的依赖链只读取本地快照。 |
| §4.2 内部 feed | `DdcTenantIngressSecurityConfiguration` 复用 SERVICE verifier 和既有审计处理。部署绑定固定控制身份、客户端、来源、scope 和应用范围。Issuer 与 resource 按 ASCII 字符串精确比较。 | `DdcTenantIngressHttpTest` 验证缺凭证或 USER token 返回 401，未知客户端及大小写不同的绑定返回 403。已确认越权返回 403，严格审计交付失败按既有错误码 `OAUTH_AUDIT_DELIVERY_UNAVAILABLE` 返回 503。 |
| §4.2、§5 权威数据 | `DdcTenantIngressLeaseService` 通过 `DdcTenantRegistry` 解析控制身份 `119667689788309504`，绑定数据租户上下文。Repository 在同一只读事务探测 PostgreSQL 主库角色，随后从两表读取一致批次。 | `DdcTenantIngressPersistenceTest` 在真实 Egon MP/ShardingSphere/PostgreSQL 18 验证租户、环境、fence 及不可变性。1,000 条 known 使用一个绑定 JSON 参数，应用权限筛选先于上限。1,001 条其他应用的异常材料进入数据库后，合法调用方仍取得自有已知 R 的撤销结果。 |
| §4.2 租约、超限与预加载 | `DdcTenantIngressLeaseService` 核对 canonical UTF-8、SHA-256、身份、Host 和 R。成功批次完整返回，授权范围超过上限或 PRIMARY 不可确认时返回 503。共享 Starter 以发起调用的单调时钟约束租约。 | `DdcTenantIngressLeaseServiceTest` 验证摘要相同时省略材料、fence 前进、乱序、PRIMARY 失败、超限和范围拒绝。管理侧 `/actuator/info` 的 `tenantIngress` 投影包含 `ready`、`instanceId` 和 `preloaded`。 |

## 受管 DDL 和部署边界

| 项目 | 值 |
| --- | --- |
| 受管版本和文件 | `20261202_001` · [V20261202_001__tianshu_tenant_ingress.sql](../../stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_001__tianshu_tenant_ingress.sql) |
| SQL SHA-256 | `983eab7204211f46d352b9cdefafad5ebc3b813d75a105abde58b9fbd3637cb6` |
| 隔离夹具拓扑指纹，升级前 | `07db191739f19bc08f22ee05d1f78c5ed3837b6ef9f77ce437472d26797313df` |
| 隔离夹具拓扑指纹，升级后 | `7a885eed926725794abb178b31a3a316cc319a8c1d2083a3e1808caacd7c9e31` |
| 逻辑与物理表 | `ddc_tenant_ingress_binding`、`ddc_tenant_ingress_snapshot` 均经 `STANDARD_TENANT_ID` 落在唯一 PostgreSQL PRIMARY 的 `public.*_t0`，保持 LOCAL 事务。 |
| 历史验证 | 13 份脚本的清单校验和全部匹配。真实升级验证从已有 12 脚本清单前进，`public.ddl_history` 与 `egon_outbox.ddl_history` 的拓扑指纹原子切换。命令复跑后两份履历一致。 |

**部署顺序**。使用独立候选的有效持久化拓扑执行 `DdcPersistenceMigrationCli upgrade-tenant-ingress --target-config <受保护配置>`，检查两份受管历史和物理 PRIMARY，然后启动消费该拓扑的新版本天枢进程。即使入口配置保持关闭，新二进制的数据库启动守卫也需要已升级的 schema 和指纹。当前夹具指纹只标识本次验证拓扑，正式目标由其有效配置计算并审阅。

共享该库的天枢 Admin 和 Worker 需要协调升级。指纹切换后，使用旧拓扑的进程重启会因数据库启动校验而拒启，回退安排必须保持二进制、拓扑和受管历史匹配。现有 Pod readiness 沿用原检查，新入口预加载状态通过独立管理投影核验。Cilium 实际来源、EndpointSlice、真实部署凭据、滚动传播与流量切换仍需环境验收。两套隔离 PostgreSQL 夹具已关闭并清理，未接入环境数据库或集群。

## 验证命令与结果

隔离 PostgreSQL 18.3 使用最终 Java 和 SQL 候选及当时的公共 Starter SHA-256 `531fa7528da45f6d1ac53fb39f49e4d4edcdb9a5e6653a44351b3c8ddb6f42bb`。通过 `TIANSHU_TENANT_INGRESS_PG_TEST=true`、`TIANSHU_TENANT_INGRESS_PG_URL`、`TIANSHU_TENANT_INGRESS_UPGRADE_CONFIG` 指向全新的 loopback 专用数据库与受保护配置运行以下选择集。

```bash
mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline \
  -Dmaven.compiler.useIncrementalCompilation=false \
  -pl stellar-enclosure-tianshu-admin -am \
  -Dtest=DdcTianshuDdlContractTest,DdcI18nTopologyUpgradeTest,DdcTenantIngressLeaseServiceTest,DdcTenantIngressHttpTest,DdcTenantIngressPersistenceTest,DdcTenantIngressConnectorTest \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

结果为 **68 项，其中 66 通过、0 失败、0 错误、2 条历史升级测试因专用环境变量未启用而跳过**。本轮 ingress PRIMARY 和受管升级都实际执行。原始日志为 `/tmp/tianshu-phase2-review-green.log`。同时执行 `git diff --check`、Mapper XML 格式检查和清单 SHA-256 核对，均通过。

对最终公共 Starter SHA-256 `46ab027177e19aebed9f4a5cbb49ff05e52b57d5f0e6ed0344830eb311e0e0c1`，刷新三个所选测试源的修改时间并用 Maven `test` 正常进入 `testCompile`。日志记录重新编译 4 个测试源，覆盖链式 setter 的 ABI 变化。

```bash
mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline \
  -Dmaven.compiler.useIncrementalCompilation=false \
  -pl stellar-enclosure-tianshu-admin -am \
  -Dtest=DdcTenantIngressConnectorTest,DdcTenantIngressHttpTest,DdcTenantIngressLeaseServiceTest \
  -Dsurefire.failIfNoSpecifiedTests=false test
```

结果为 **8 项通过，0 失败、0 错误、0 跳过**。`javap` 核对 HTTP 测试中的三个 setter 调用均使用返回 `TenantIngressProperties` 的描述符。原始日志为 `/tmp/tianshu-phase2-final-starter-abi.log`。最终重编译复验覆盖连接器、HTTP 和租约服务，真实 PostgreSQL 证据采用上面单列的运行记录。

### 集成提交前的最终 Starter 复验

最终集成使用公共 Starter SHA-256 `043f57f2a1a608230dedc327c692d4d2653a0075ff4a9969b13413adf6c391b4`。保留上述两次原始制品和运行记录。用相同的三类 Maven 选择集重新编译 5 个生产源和 5 个测试源，**8 项通过，0 失败、0 错误、0 跳过**。构建前后核对 Maven 实际依赖路径中的 JAR 摘要一致，Surefire 测试类路径使用同一制品。另以该 JAR 的 `@JsonValue` 及实际 Jackson 运行时验证 `PREPARED`、`SERVING`、`REVOKED` 三种状态的原值序列化与反序列化。日志为 `/tmp/tianshu-phase2-final-043f57f2.3KL4bU`。本次兼容复验沿用上方已清理的隔离 PostgreSQL 运行证据。

## Manual Checks

| ID | 状态 | 文件或行为证据 |
| --- | --- | --- |
| MC-ARCH-001 | PASS | 原 admin 的 controller、security、service、repository、DAO 分层。持久化投影和 SQL 留在原模块。 |
| MC-REUSE-001 | PASS | 使用现有 Egon MP/SDJ、Tianshu 受管拓扑升级、IdP verifier 和审计处理，以及公共 Starter 的快照和租约。 |
| MC-DEP-001 | PASS | POM 和依赖声明无改动。Tomcat、Spring Validation 和 Jackson 来自现有模块依赖。 |
| MC-NAME-001 | PASS | `DdcTenantIngressSnapshotPO`、`DdcTenantIngressLeaseRowBO`、`KnownRevisionBO` 和 feed DTO 按角色命名。 |
| MC-VALID-001 | PASS | `DdcTenantIngressLeaseController.readCommand` 限长并校验 JSON 字段类型、未知或重复字段，`ValidationUtils` 执行既有 Jakarta 约束级联。PO 使用 Insert/Persisted 分组。 |
| MC-MODEL-001 | PASS | PO 采用 Lombok 和 `EgonModel` 的继承约定。只读投影与修订键用 record。 |
| MC-CONVERT-001 | N/A | 命名 Mapper XML 直接映射只读查询投影。协议校验与序列化沿用公共 codec。该变更无新业务 Converter。 |
| MC-LOG-001 | PASS | 控制器、服务、仓库和安全配置使用 `@Slf4j`。权威读取故障只记录异常类型。 |
| MC-BEAN-001 | PASS | 显式 Bean 名称和 Lombok 构造器注入。业务 Bean 用 `@Autowired`，需锁定的依赖用 `@Qualifier`。 |
| MC-UTIL-001 | PASS | 使用 JDK、Spring、现有 Jackson 和 Egon 工具，事务探针复用 `DataSourceUtils`。 |
| MC-JSON-001 | PASS | Jackson 处理 feed，公共 codec 验证原始 canonical UTF-8 及摘要后安全序列化。 |
| MC-TIME-001 | PASS | 权威时间使用 `Clock.systemUTC()`、`Instant`、`Duration`，消费端通过公共 Starter 使用单调租约截止时间。 |
| MC-CONFIG-001 | PASS | profile 继续共享 `egon-tianshu-persistence.yml`。新入口默认关闭，启用必须显式 NONE，两条新表路由与候选覆盖一致。 |
| MC-PATTERN-001 | PASS | 公共 `TenantIngressSnapshotLeaseSource` 连接本地主库或远程 feed。HTTP 入口、服务与 Mapper 边界分明。 |
| MC-SCOPE-001 | PASS | 天枢变更限已批准的 Phase 2 权威和接入路径。旧部署 overlay 由集成负责人保留基线。 |
| MC-TEST-001 | PASS | 隔离 PG、受管 DDL、连接器、HTTP、租约、最终依赖 ABI、Mapper XML 和 diff 验证见上表。 |
| MC-BLOCKER-001 | PASS | 本机验证门槛闭合。环境验收项见部署边界，供后继阶段追踪。 |

## Java 字面规则

| 规则 | 状态 | 实现与验证 |
| --- | --- | --- |
| 1 | PASS | PO、BO、DTO、Service、Repository 和 Mapper 对应实际职责，源码检查和最终 testCompile 通过。 |
| 2 | PASS | feed 入口一次校验请求形状并执行 Jakarta 级联，known 的重复和 BIGINT 边界在服务校验，PO 按 Insert/Persisted 组表达数据库约束。 |
| 3 | PASS | 普通持久化类沿用 Lombok builder 与超类相等性。键和查询投影用值 record。XML 直接映射，业务 Converter 没有新增。 |
| 4 | PASS | 使用显式 Bean 名称、`@Slf4j`、Lombok 构造注入、明确 `@Autowired` 和有区分性的 Qualifier。 |
| 5 | PASS | JDK、Spring 和组件现有工具覆盖读取、哈希和事务，未增加工具库。 |
| 6 | PASS | Spring Boot Jackson 为 JSON 栈，三种数据库状态通过显式稳定字符串分支转换，没有使用 ordinal。 |
| 7 | PASS | 继承共享持久化配置，新增 Connector 在启用时校验显式转发策略。旧 profile 的配置形状保持可用。 |
| 9 | PASS | 共享 Source SPI 表达本地 PRIMARY 与远程 feed 的必要变体，天枢保留直接的控制器与服务调用。 |
| 10 | PASS | 服务器时间和持续时间使用 `java.time`，应用租约的实际截止按公共单调时钟执行。 |
| 11 | PASS | 原三层结构和 Egon MP/SDJ 延续。Host 绑定位和修订号是永久身份键，数据库约束 `deleted_at IS NULL` 并拒绝删除，撤销使用状态和 fence。发布侧 Outbox 事件归后继阶段。 |
