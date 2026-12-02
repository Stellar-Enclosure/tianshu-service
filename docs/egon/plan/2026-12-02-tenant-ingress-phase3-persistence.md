# Phase 3 租户入口持久化与受管升级执行计划

主代理已批准接口和执行计划。RED 基线为天枢 `7c970dd4aee4ad3ff86894c2a895536b72729b7f`，待交付基线包含隔离配置 scope 的 `6bd91ea`。需求来自 Phase 0 契约 §4.2、§5 和 T08。实施限定于天枢 Admin 的关系持久化和数据库升级。应用层负责文档校验、配置行锁、任务与 Outbox 的事务、外部调用和后续回执编排。

## 要求与边界

| 要求 | 持久化结果 |
| --- | --- |
| PG-01 | 保留 code、应用 Host、认证 Host 和最初发布来源。创建或接管的真实身份首次验证后绑定，可空阶段不产生运行绑定。保留键用数据库全局唯一约束和禁止删除触发器保护。 |
| PG-02 | 将配置版本引用、changeId、已接受的规范化材料和摘要作为永久事实保存。配置项的 published_version 是已接受版本指针。复用配置行 FOR UPDATE 串行化相同控制文档。 |
| PG-03 | 以 owner/changeId/code/step 作为重试标识。请求摘要固定，成功结果固定，失败允许重试。状态和尝试次数采用 CAS。 |
| PG-04 | 意图栅栏与现有 Phase 2 运行绑定栅栏在一个本地写事务推进。仅当前已接受版本和已验证真实身份可插入 PREPARED 快照。容量上限为 1000。旧租约按现有 Phase 2 主库查询及栅栏失效。 |
| PG-05 | 沿用现有发布任务行与展示字段。专用 SQL 使用 tenant、id、config item、changeId、revision、attempt、version、status 和 kind 栅栏。Phase 3 任务进度只能进入 PUBLISHING、FAILED、SUPERSEDED。 |
| PG-06 | 在已有迁移清单后追加单一版本。新显式升级仅接受上一版 Phase 2 路由和历史，在原有机制中验证安装并原子提升两套迁移历史的指纹。 |

## 步骤与文件

| 顺序 | 路径（相对于天枢） | 内容 |
| --- | --- | --- |
| 1 | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcTianshuDdlContractTest.java` | 先验证第十四条脚本、三条新路由与 Phase 2 前缀完整性，RED 应为缺少 Phase 3。 |
| 2 | `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_002__tianshu_tenant_ingress_management.sql`、同目录 `repository-manifest.json` | 追加三张技术表与不可变触发器，登记新版本的 SHA-256。 |
| 3 | `stellar-enclosure-tianshu-admin/src/main/resources/egon-tianshu-persistence.yml`、Admin Java 根下 `config/DdcTenantIngressManagementPersistenceGuard.java`、`config/DdcDatabaseReadyValidator.java` | 追加三条单槽 PRIMARY tenant 路由，校验表形状、关键约束和触发器。 |
| 4 | Admin Java 根下 `migration/DdcPersistenceMigrationCli.java` 与 `migration/DdcI18nTopologyUpgrade.java` | 增加 `upgrade-tenant-ingress-management --target-config <path>`，保持已有升级模式的路由与迁移前缀。 |
| 5 | Admin Java 根下 `model/po/DdcTenantIngress{Intent,Desired,Step,ManagementBinding}PO.java`、`model/bo/DdcTenantIngress{Intent,Desired,Step}BO.java`、`model/convertor/DdcTenantIngress{Intent,Desired,Step}Converter.java` | 持久化类使用 EgonModel 和约束分组，BO 使用不可变 record，PO→BO 由 MapStruct 和 BaseForwardConverter 负责。ManagementBindingPO 映射既有 Phase 2 绑定，不产生新表。 |
| 6 | Admin Java 根下 `dao/DdcTenantIngressManagementMapper.java`、`repository/DdcTenantIngressManagementRepository.java`、`repository/impl/DdcTenantIngressManagementRepositoryImpl.java`；资源根下 `mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml` | 通过已有 MP Starter Named XML 实现语义读写，写操作要求调用方开启短本地事务。 |
| 7 | Admin 测试根下 `repository/DdcTenantIngressManagementPersistenceTest.java`、`repository/DdcTenantIngressPersistenceTest.java`、`migration/DdcI18nTopologyUpgradeTest.java` | 复用本地 PostgreSQL 夹具验证正常、竞争、事务回退、栅栏及升级重试。Phase 2 夹具固定选取其自身迁移版本。 |

上述 Admin Java 根为 `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin`，测试根为同模块 `src/test/java/top/egon/cola/component/tianshu/admin`。第 2 步是在已安装传统包结构中的关系演进，包含外键与版本触发器，按生效 Plan 实现并交 MP-SDJ 管理。native 项目初始 CREATE 模板不覆盖此入口。复用同模块已使用的 EgonModel、EgonColaMapper、EgonColaRepository、BaseForwardConverter、EgonColaIdentifierGenerator、DDL Runner 和 Outbox 升级。无需新增 Maven 依赖。

## 事务与 PostgreSQL 行为

- 意图表唯一约束为 `code`、`host`、`auth_host`。应用 Host 锁定入口域名 profile 和 code，认证 Host 由同一 host 派生，应用 code 拒绝 `auth-` 前缀。该单物理库保证这些索引的全局约束。索引承担接受阶段并发冲突检测，成本为每新保留键一次 B-tree 写入。应用层读意图仅按控制租户和环境，数据量受本轮 profile 限制。
- Desired 唯一键为 `(tenant_id,config_item_id,revision)` 与 `(tenant_id,change_id)`，外键引用现有精确配置版本。Step 唯一键为 `(tenant_id,change_id,code,step)`，引用对应 desired。SQL 为有明确等值路由的点读、锁、插入与 CAS。固定原文和摘要保留 UTF-8 字节，不将 PostgreSQL jsonb 重序列化当作权威字节。
- 接受事务按配置行、意图行稳定顺序执行。外部步骤位于事务外。后续封装快照先锁定并检查当前配置版本，再比较 desired/intent 的 CAS 状态。绑定与快照写入同一事务。失效的 Phase 2 行保留用于确认旧栅栏。
- `lockIntents` 在初次发布无行时返回空集合。并发发布先锁配置行。已接受版本提供小字段锁定投影，步骤写入只读取该投影。工作器在同一事务内核对任务 attempt，再调用步骤 CAS。历史回执以 changeId 一次批量读取。
- 保留已有 Phase 2 Host 时，只允许 ADOPT 指定其精确身份。意图继承运行绑定当前 fence 和 revoked，等待外部验证后再附加真实身份。移除应用也递增栅栏，即使 revoked 保持原值。
- 新 SQL 建表、函数和触发器，无旧表扫描与回填。外键声明对现有被引用表取短时锁，调用方仍须遵守现有升级锁和语句超时。新表普通 WAL 按既有恢复流程复制，未验证生产延迟或备库。持久事实无自动清理，现有 autovacuum 保持负责小范围状态更新产生的死元组。无新配置项、分区或扩展。
- 由新版本 CLI 在新实例启动前执行显式升级。新 SQL 和旧指纹历史先提交，已验证的两套历史指纹再在同一物理事务提升。中间状态重跑同一命令。保留全部旧 SQL 校验和及已写事实。回退应用版本需要保持历史指纹和路由兼容策略，禁止手工倒退指纹或删除永久保留键。

## 本地验证

- RED／GREEN 使用 Java 25、已缓存 Maven 依赖和独立 checkout。运行 `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressManagementPersistenceTest,DdcTenantIngressPersistenceTest,DdcI18nTopologyUpgradeTest,DdcTianshuDdlContractTest,DdcI18nUpgradeCliTest,DdcAdminContextSmokeTest,DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- PostgreSQL 18.3 使用现有 Phase 2 夹具的 loopback 与空库校验。测试命令启用 `TIANSHU_TENANT_INGRESS_PG_TEST`、`TIANSHU_CLOUD_UPGRADE_IT_ENABLED` 和 `TIANSHU_SERVICE_OBSERVATION_UPGRADE_IT_ENABLED`，分别提供本地 JDBC URL 或受保护的测试配置。独立数据库验证 MP 事务、包含 Outbox history 的物理主库升级与重复 CLI。正常路径覆盖已接受材料、真实身份及 PREPARED。竞争与失败覆盖全局唯一、写事务回退、成功保留、旧版本栅栏、失败重试、容量与旧 desired 拒绝。升级覆盖已提交 SQL 而尚未提升指纹的重跑。
- 验证精确路径 `git diff --check`、历史摘要、XML Mapper、Spring 注入、真实 PG 的实际通过/跳过数量。原始证据留在执行回执。候选通过独立 17 项 Manual Check 与 10 项 Literal Rule 后，以 `feat(tianshu): persist tenant ingress management progress` 路径限定提交。无远程推送。

## 执行复核

- RED 在 `7c970dd` 上运行 `DdcTianshuDdlContractTest#tenantIngressManagementAddsOneManagedVersionAndThreeExactRoutes`。一项测试因期望 14 条脚本而只找到 13 条失败。
- 迁移清单的前 13 条与 `7c970dd` 完全一致，14 条脚本逐一按实际字节核对 SHA-256。新增脚本摘要为 `6e4d1f839edbe64a65a6a1d543fe7147f09a8b0eabf8b05407d6af6f25d15d34`。
- 同一 PostgreSQL 事务的命名 Mapper INSERT 明确写入 `deleted_at = NULL`。模型护栏在实际持久化路径执行。配置版本夹具按既有约束写入 `manifest_json`，历史升级夹具应用现有 Outbox queue-member/lease 路由，以与当前受管组件一致。
- GREEN 在 `6bd91ea` 上使用同字节实现与测试执行，共 91 项通过，零失败、零错误、零跳过。六个数据库夹具验证两阶段 Repo、两阶段租户入口 CLI 和两个历史 CLI。历史 cloud 测试向升级过程注入历史更新失败，验证原有指纹保持一致并可续跑。
- PostgreSQL 18.3 的回滚探针确认新表声明外键会在被引用的 `ddc_config_version_t0` 上取得 `ShareRowExclusiveLock`。受管迁移应在写入窗口受控且可观察锁等待时执行。
- 运行或部署环境上的锁等待、数据规模、WAL 和备库回放没有在本计划验证。正式部署仍依赖平台批准、目标配置、备份与维护窗口。

### Manual Checks

| 检查 | 判定 | 候选依据 |
| --- | --- | --- |
| MC-ARCH-001 | PASS | 沿用 Admin 的 config、migration、model、dao 和 repository 分层。 |
| MC-REUSE-001 | PASS | 使用 Egon MP Starter、ID 生成器、DDL Runner、既有 LOCAL TM 和历史指纹提升。 |
| MC-DEP-001 | PASS | 精确候选未修改 POM 或锁文件。 |
| MC-NAME-001 | PASS | PO、BO、Command、Mapper、Repository 和 Guard 角色对应各唯一职责。 |
| MC-VALID-001 | PASS | PO 字段使用 Insert/Persisted 分组和数据库形状约束，PG 测试覆盖有效写与唯一、不可变、状态约束拒绝。 |
| MC-MODEL-001 | PASS | 四个普通 PO 用 Lombok 和 EgonModel，三个不可变业务快照与命令用 record。 |
| MC-CONVERT-001 | PASS | 三个 MapStruct `BaseForwardConverter` 从 PO 单向投影 BO，实际 PG 测试注入生成 Bean。 |
| MC-LOG-001 | PASS | Repo 和 readiness Bean 使用 Slf4j，CLI 记录模式和路由指纹，日志路径未输出材料、密码或回执。 |
| MC-BEAN-001 | PASS | Repo 和 validator 保持显式 Bean 名、Lombok 构造注入、Autowired 和必要 Qualifier，编译及上下文通过。 |
| MC-UTIL-001 | PASS | 复用 JDK、Jackson、MP Starter 和既有 MVC/数据库类型处理。 |
| MC-JSON-001 | PASS | 任务 evidence 使用既有 Jackson JSONB handler，BO 的规范化字节由 text 与原始 SHA 约束保留。 |
| MC-TIME-001 | PASS | 审计精度采用 java.time Instant 微秒，任务保留现有 LocalDateTime 更新列，未引入日期运算或时区变更。 |
| MC-CONFIG-001 | PASS | application.yml 包含唯一共享 persistence 配置，三条路由在同一配置声明。 |
| MC-PATTERN-001 | PASS | Repo 是可替换语义端口，步骤和任务状态走直接 CAS，无额外框架。 |
| MC-SCOPE-001 | PASS | 26 条归属路径核对，旧 SQL、通用 DAO、调用方和 Phase 2 服务逻辑不改。 |
| MC-TEST-001 | PASS | RED 命中缺少 Phase 3。GREEN 91 项全过，核对迁移 SHA 与候选差异。 |
| MC-BLOCKER-001 | PASS | 夹具契约、MP 写入护栏、历史 Outbox 路由及复跑缺口均经 GREEN 关闭。 |

### Literal Rules

| 规则 | 判定 | 候选依据 |
| --- | --- | --- |
| Rule 1 | PASS | 手写 PO/BO/Command 按角色命名，Mapper/Repository 保留框架名称。 |
| Rule 2 | PASS | 文档输入由 owning use case 验证，内部 PO 只校验 DB 形状，步骤 CAS 由 SQL 和应用锁协作。 |
| Rule 3 | PASS | MapStruct 生成三种 BO 转换，四个 PO 通过 Lombok 构建与实际映射，record 为不可变标量。 |
| Rule 4 | PASS | Repository 与验证 Bean 具备 Slf4j、编译验证的注入构造函数及命名限定。 |
| Rule 5 | PASS | 未引入工具库，命名 XML 与组件现有标识、校验、DDL 接口复用。 |
| Rule 6 | PASS | 既有任务 DTO 不变，Jackson handler 写 evidence，重试 phase PROVISIONING 的数据库断言通过。 |
| Rule 7 | PASS | 三条新增路由进入共享 persistence.yml，现有升级模式移除对应后置路由，旧配置夹具回归通过。 |
| Rule 9 | PASS | 事务中执行简单短 CAS 查询与写入，独立语义端口供工作器使用。 |
| Rule 10 | PASS | 审计和任务时间沿用 Instant/LocalDateTime，候选导入检查未发现旧日期工具。 |
| Rule 11 | PASS | 保持天枢现有三层包，MP-SDJ 运行新单一 SQL，永久技术键用不可删除检查保护，Outbox 事务由所属用例集成。 |
