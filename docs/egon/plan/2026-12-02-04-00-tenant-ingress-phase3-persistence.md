# Phase 3 租户入口持久化与受管升级实施计划

| Field | Value |
| --- | --- |
| Document | 2026-12-02-04-00-tenant-ingress-phase3-persistence.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 04:00 PST |
| Updated | 2026-12-02 04:00 PST |
| Owner | Tianshu Admin |
| Repository | tianshu-service |
| Scope | Phase 3 租户入口持久化与受管升级 |
| Source Requirement | 已授权 Phase 3 §4.2、§5、§5.1、§7 T08 |
| Baseline Revision | 0b06f615be2efea2d9b737e47d8794fe0ed66730 |
| Implements Spec | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9，审计时契约内容 dee6fb6eb0c01c91eef7287e87a8768a8cd2cea9 |
| Effective Specs | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [控制 scope](2026-12-02-01-52-tenant-ingress-phase3-scope.md), [文档 intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md) |
| Supersedes | [原简版执行计划](2026-12-02-tenant-ingress-phase3-persistence.md) |
| Superseded By | None |
| Related Plans | [持久化工作流验收](2026-12-02-02-58-tenant-ingress-phase3-t08-persistence.md), [feed 纠正](2026-12-02-03-41-tenant-ingress-phase3-feed-corrections.md) |
| Implementation Revision | 7f7125920216e9e0c7fbc717a4e0e2de7cddf496 |

## 1. Summary

通过现有物理 PRIMARY 和受管迁移持久化租户入口的永久保留键、已接受文档、步骤回执和精确任务进度。 原简版计划在实施前获批并随交付提交。最终审计对原路径执行严格结构校验，复现 40 个文件名、元数据、章节与步骤结构错误。本次四文档纠正将原批准边界和验收证据规范化为 v6，旧地址成为兼容入口。§5 和 §7 记录原提交的范围与历史执行，代码、受管 SQL 及依赖无新改动。当前结构校验只对这次创建的规范版本成立。

## 2. Target Spec and Effective Design

### 2.1 Primary target

[租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) §4.2、§5、§5.1、§7 T08。

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | 已批准的 Phase 3 | §4.2、§5、§5.1、§7 T08 | 通过现有物理 PRIMARY 和受管迁移持久化租户入口的永久保留键、已接受文档、步骤回执和精确任务进度。 |

### 2.3 Superseded or excluded content

外部 owner 调用、文档解析、应用接收事务与 Outbox 由原调用方步骤负责。此处记录最初持久化边界。其后 feed 纠正用全部保留快照替代活动快照计数。 本文件取代原简版的 Plan 角色，原证据保留在附录。

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §4.2、§5.1 | 全局保留 code、应用 Host 和认证 Host，固定原始意图。 | 同名跨 owner 冲突，绑定首次真实身份后不可更换。 | 配置锁、意图表和约束。 |
| PLAN-REQ-002 | §4.2、§5.1 | 固定配置修订、changeId、规范文档及摘要。 | 只读已接受材料，拒绝旧 head 与非等价重放。 | Desired、配置版本外键和仓库。 |
| PLAN-REQ-003 | §4.2、§5.1 | 按 owner、changeId、code、step 持久化固定请求摘要与成功结果。 | 失败可重试，成功不可覆盖，CAS 拒绝并发过期写。 | 步骤表、named XML 与 CAS。 |
| PLAN-REQ-004 | §4.2 | 同事务推进意图和旧绑定栅栏，只允许当前已验证真实身份封装。 | PREPARED 原子写入，旧 fence 不续租，容量固定上限。 | 绑定适配、快照和 PRIMARY。 |
| PLAN-REQ-005 | §4.2、§5.1 | 复用原有发布任务，精确绑定 owner、config、change、revision、attempt、version 和 kind。 | 保持 PUBLISHING、FAILED、SUPERSEDED，旧回调拒绝。 | 专属仓库和任务 SQL。 |
| PLAN-REQ-006 | §4.2、§7 T08 | 追加单一版本并断言精确三条 PRIMARY 路由。 | 两套历史指纹原子提升，支持可恢复的重跑。 | CLI、route guard、清单与 DDL。 |

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

已有 Phase 2 绑定和快照，缺少 Phase 3 技术表、专属仓储和受管升级命令。 先让现有门槛复现具体缺口，再按 §7 逐文件交付。在原单物理 PRIMARY 上原子推进栅栏，固定已接受文档与成功回执，保留原发布任务和 PREPARED 快照。

### 4.2 Test-first strategy

历史 RED checkout 为 `7c970dd4aee4ad3ff86894c2a895536b72729b7f`。14 条脚本的断言在 7c970dd 只读到 13 条。 后续物理集成用同模块现有 fixture 验证。

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | [控制 scope](2026-12-02-01-52-tenant-ingress-phase3-scope.md), [文档 intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md) | 独立所有者服务及其他模块。 | 同一 Maven target 及 §5 文件。 | 使用独立 checkout 与一次性 PRIMARY。 |

### 4.4 Commit boundaries

原版本作为一个可构建且可独立核查的提交，包含 §5 的 26 条精确路径。当前纠正只更新两份规范 Plan 和两份兼容入口。原版本及测试结论以其 Git 记录为准。

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- |
| 受管迁移及 ready | Required §4.2、§5、§5.1、§7 T08 | 既有 Phase 2 routes、DDL runner 和 outbox history。 | 用现有接口落实三表、历史指纹与 ready guard。 | 复用既有的进程、表关系或事务。 | DDL 合同 RED作为验收门槛。 |
| 保留、desired、步骤和任务 | Required §4.2、§5、§5.1、§7 T08 | 配置版本、PRIMARY、现有任务。 | 用现有接口落实持久事实和专属 CAS。 | 复用既有的进程、表关系或事务。 | 实际事务、唯一冲突和失败重试作为验收门槛。 |
| Phase 2 绑定和封装 | Required §4.2、§5、§5.1、§7 T08 | 已有 binding/snapshot 及锁。 | 用现有接口落实当前版本 PREPARED。 | 复用既有的进程、表关系或事务。 | 旧版本、撤销和容量用例作为验收门槛。 |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| 受管迁移及 ready | PLAN-REQ-006 | DDL 合同 RED | 既有 Phase 2 routes、DDL runner 和 outbox history | 三表、历史指纹与 ready guard | 入口发布与交付工作流 | Step 1 |
| 保留、desired、步骤和任务 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-005 | 实际事务、唯一冲突和失败重试 | 配置版本、PRIMARY、现有任务 | 持久事实和专属 CAS | 入口发布与交付工作流 | Step 1 |
| Phase 2 绑定和封装 | PLAN-REQ-004 | 旧版本、撤销和容量用例 | 已有 binding/snapshot 及锁 | 当前版本 PREPARED | 入口发布与交付工作流 | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| 数据库与模型 | 原管理仓储、MyBatis named XML、Lombok 与 MapStruct | §4.2、§5、§5.1、§7 T08 | 复用单 PRIMARY 和模型护栏。 | Step 1, MC-ARCH-001, MC-REUSE-001 |
| 受管拓扑 | DdcPersistenceMigrationCli、DdcI18nTopologyUpgrade | §4.2、§5、§5.1、§7 T08 | 保留旧历史与精确新增路由。 | Step 1, MC-ARCH-001, MC-REUSE-001 |
| 锁和范围 | Phase 2 绑定、快照及发布任务 | §4.2、§5、§5.1、§7 T08 | 短本地事务，无并行数据源。 | Step 1, MC-ARCH-001, MC-REUSE-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| 数据库与模型 | EgonModel、MP Mapper 和 BaseForwardConverter | 原管理仓储、MyBatis named XML、Lombok 与 MapStruct | 复用单 PRIMARY 和模型护栏 | Reuse | 原提交无新增依赖，专属代码见 §7。 | Step 1, MC-REUSE-001, MC-DEP-001 |
| 受管拓扑 | EgonColaPostgreDdlRunner 与已有历史提升 | DdcPersistenceMigrationCli、DdcI18nTopologyUpgrade | 保留旧历史与精确新增路由 | Reuse | 原提交无新增依赖，专属代码见 §7。 | Step 1, MC-REUSE-001, MC-DEP-001 |
| 锁和范围 | 现有 config row、tenant context 与 TransactionManager | Phase 2 绑定、快照及发布任务 | 短本地事务，无并行数据源 | Reuse | 原提交无新增依赖，专属代码见 §7。 | Step 1, MC-REUSE-001, MC-DEP-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §4.2、§5、§5.1、§7 T08 | 手写 PO/BO/Command 按角色命名，Mapper/Repository 保留框架名称。 | §7 精确路径 | 手写 PO/BO/Command 按角色命名，Mapper/Repository 保留框架名称。 | MC-NAME-001 | Step 1 | PASS |
| Rule 2 | §4.2、§5、§5.1、§7 T08 | 文档输入由 owning use case 验证，内部 PO 只校验 DB 形状，步骤 CAS 由 SQL 和应用锁协作。 | §7 精确路径 | 文档输入由 owning use case 验证，内部 PO 只校验 DB 形状，步骤 CAS 由 SQL 和应用锁协作。 | MC-VALID-001 | Step 1 | PASS |
| Rule 3 | §4.2、§5、§5.1、§7 T08 | MapStruct 生成三种 BO 转换，四个 PO 通过 Lombok 构建与实际映射，record 为不可变标量。 | §7 精确路径 | MapStruct 生成三种 BO 转换，四个 PO 通过 Lombok 构建与实际映射，record 为不可变标量。 | MC-MODEL-001 | Step 1 | PASS |
| Rule 4 | §4.2、§5、§5.1、§7 T08 | Repository 与验证 Bean 具备 Slf4j、编译验证的注入构造函数及命名限定。 | §7 精确路径 | Repository 与验证 Bean 具备 Slf4j、编译验证的注入构造函数及命名限定。 | MC-BEAN-001 | Step 1 | PASS |
| Rule 5 | §4.2、§5、§5.1、§7 T08 | 未引入工具库，命名 XML 与组件现有标识、校验、DDL 接口复用。 | §7 精确路径 | 未引入工具库，命名 XML 与组件现有标识、校验、DDL 接口复用。 | MC-UTIL-001 | Step 1 | PASS |
| Rule 6 | §4.2、§5、§5.1、§7 T08 | 既有任务 DTO 不变，Jackson handler 写 evidence，重试 phase PROVISIONING 的数据库断言通过。 | §7 精确路径 | 既有任务 DTO 不变，Jackson handler 写 evidence，重试 phase PROVISIONING 的数据库断言通过。 | MC-JSON-001 | Step 1 | PASS |
| Rule 7 | §4.2、§5、§5.1、§7 T08 | 三条新增路由进入共享 persistence.yml，现有升级模式移除对应后置路由，旧配置夹具回归通过。 | §7 精确路径 | 三条新增路由进入共享 persistence.yml，现有升级模式移除对应后置路由，旧配置夹具回归通过。 | MC-CONFIG-001 | Step 1 | PASS |
| Rule 9 | §4.2、§5、§5.1、§7 T08 | 事务中执行简单短 CAS 查询与写入，独立语义端口供工作器使用。 | §7 精确路径 | 事务中执行简单短 CAS 查询与写入，独立语义端口供工作器使用。 | MC-PATTERN-001 | Step 1 | PASS |
| Rule 10 | §4.2、§5、§5.1、§7 T08 | 审计和任务时间沿用 Instant/LocalDateTime，候选导入检查未发现旧日期工具。 | §7 精确路径 | 审计和任务时间沿用 Instant/LocalDateTime，候选导入检查未发现旧日期工具。 | MC-TIME-001 | Step 1 | PASS |
| Rule 11 | §4.2、§5、§5.1、§7 T08 | 保持天枢现有三层包，MP-SDJ 运行新单一 SQL，永久技术键用不可删除检查保护，Outbox 事务由所属用例集成。 | §7 精确路径 | 保持天枢现有三层包，MP-SDJ 运行新单一 SQL，永久技术键用不可删除检查保护，Outbox 事务由所属用例集成。 | MC-ARCH-001 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Required

| Time ID | Fields/symbols | Semantics | Java/runtime type | Storage policy | Wire policy | Business zone source | Display zone source | Boundary / DST rules | Precision / Clock | Compatibility | Verification |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TIME-001 | 新管理表和 Phase 2 绑定的 create_time、update_time | Occurred instant | Instant | UTC instant | Internal | Not applicable: 绝对审计时刻 | Not applicable: 数据库内部字段 | 毫秒之外保留 PostgreSQL 微秒边界 | WriteContextBO 使用 Instant 截断到微秒 | 继续 Egon 持久审计列约定 | Step 1, TEST-001 |
| TIME-002 | 现有发布任务 changedAt、updated_at | Occurred instant | LocalDateTime | Legacy UTC | Internal | Not applicable: UTC 审计时刻 | Not applicable: 内部任务列 | 原 UTC 转换由既有任务写入方负责 | 复用调用方给定时间 | 将旧 LocalDateTime 列按 UTC 映射，继续现有表示 | Step 1, TEST-001 |

## 5. Change File Tree

以下为历史提交的精确路径和操作，其中旧简版 Plan 作为当时的执行记录纳入提交。本次文档规范化的四路径另见附录。

- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcTianshuDdlContractTest.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_002__tianshu_tenant_ingress_management.sql`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/repository-manifest.json`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/egon-tianshu-persistence.yml`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressManagementPersistenceGuard.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcDatabaseReadyValidator.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgrade.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcPersistenceMigrationCli.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressIntentPO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressDesiredPO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressStepPO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressManagementBindingPO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressIntentBO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressDesiredBO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressStepBO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressIntentConverter.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressDesiredConverter.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressStepConverter.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`
- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgradeTest.java`
- CREATE `docs/egon/plan/2026-12-02-tenant-ingress-phase3-persistence.md`

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

命中缺口的基线为 `7c970dd4aee4ad3ff86894c2a895536b72729b7f`，原提交直接父版本为 `0b06f615be2efea2d9b737e47d8794fe0ed66730`。原候选和已提交 HEAD 的执行成果见附录。

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| 本地执行环境 | Java 25、本地缓存的 Maven 依赖与 UTF8 PostgreSQL 18.3 loopback。启用 TIANSHU_TENANT_INGRESS_PG_TEST、TIANSHU_CLOUD_UPGRADE_IT_ENABLED 与 TIANSHU_SERVICE_OBSERVATION_UPGRADE_IT_ENABLED，使用独立数据库及受保护的测试配置。 | 不接入部署集群。 | 实际 Spring、MP 和受管 PRIMARY。 |
| 静态回归 | `git diff --check` 及 §8 命令 | 只验证约定路径。 | 模块与当前源。 |

### 6.3 Immutable constraints and approved decisions

单一 V20261202_002，保留前 13 份 SQL 的原始字节和历史。控制文档的 config 行先于 intent 锁。单写库执行永久全局键约束，应用层经短本地事务装配步骤。命名 XML 和已有 Egon MP Starter 是实际持久化路径。

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | 规范文档保留原提交文件顺序与实际范围。 | 原提交 `7f7125920216e9e0c7fbc717a4e0e2de7cddf496` 和原简版。 | 保留原接受边界与复核结果。 | 通过 Git 清单与原证据逐项核对。 |
| PLAN-CLAR-002 | 保持部署验收为独立边界。 | 历史本地回滚探针观察到被引用配置版本表锁。实际升级 fixture 验证重跑与历史失败原子回滚。 | 本地工作仍按已有物理 fixture 验证。 | §9 记录上线检查。 |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Phase 3 租户入口持久化与受管升级

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005, PLAN-REQ-006
- Dependencies: [控制 scope](2026-12-02-01-52-tenant-ingress-phase3-scope.md), [文档 intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md)
- Baseline state: 已有 Phase 2 绑定和快照，缺少 Phase 3 技术表、专属仓储和受管升级命令。
- Observable outcome: 在原单物理 PRIMARY 上原子推进栅栏，固定已接受文档与成功回执，保留原发布任务和 PREPARED 快照。
- End state: 已于 `7f7125920216e9e0c7fbc717a4e0e2de7cddf496` 实施，附录保留原本地交付证据。
- Test-first gate: Required — 14 条脚本的断言在 7c970dd 只读到 13 条。
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcTianshuDdlContractTest.java`

- Purpose: 覆盖 PLAN-REQ-006 的 DdcTianshuDdlContractTest 边界。
- Symbols: `DdcTianshuDdlContractTest`
- Repository evidence: 旧清单止于 Phase 2。
- Dependencies and consumers: DDL runner、实际 manifest 和路由配置。
- Why now: 先证明基线缺口，再接通实现。
- Contract/signature changes: 历史步骤追加验收断言，复用现有测试接口。
- Input/output and state mapping: 前 13 个版本与完整脚本字节用于期望对照。
- Error and edge behavior: 静态回归；RED 缺少 Phase 3，旧历史任何漂移均失败。
- Standards impact: MC-SCOPE-001、MC-TEST-001，必要依赖复用对应 Spring 或真实主库 fixture。
- Literal rule enforcement: Rule 1, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 验证第十四条脚本与精确三条路由，核对前缀 SHA-256。
- Verification contribution: 基线少一个脚本，候选逐项校验 14 个摘要。
- After this file: DdcTianshuDdlContractTest 的 PLAN-REQ-006 边界纳入原提交。

#### File 2 — `CREATE stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_002__tianshu_tenant_ingress_management.sql`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005, PLAN-REQ-006 的 V20261202_002__tianshu_tenant_ingress_management 边界。
- Symbols: `V20261202_002__tianshu_tenant_ingress_management`
- Repository evidence: 现有配置版本提供可引用的候选键，Phase 2 有运行绑定与快照。
- Dependencies and consumers: 旧配置版本、Phase 2 物理槽、管理仓库。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 更改受管资源内容，保持已有版本与外部接口。
- Input/output and state mapping: 配置修订关联 desired，changeId 关联 intent/step。保留键在单 PRIMARY 全局唯一。
- Error and edge behavior: 实际 PostgreSQL 写成功、跨 owner 唯一冲突、不可删和不可改。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-CONFIG-001，复用受管路径和既有配置。
- Literal rule enforcement: Rule 2, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 新增三张永久技术表、外键和不可变触发器。使用受管 SQL 强制验证规范摘要、状态和唯一键。
- Verification contribution: 物理库验证唯一冲突、不可变约束和封装事务。
- After this file: V20261202_002__tianshu_tenant_ingress_management 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005, PLAN-REQ-006 边界纳入原提交。

#### File 3 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/repository-manifest.json`

- Purpose: 覆盖 PLAN-REQ-006 的 repository-manifest 边界。
- Symbols: `repository-manifest`
- Repository evidence: 已有 13 条经过执行的脚本。
- Dependencies and consumers: 新 SQL、历史版本和受管 DDL runner。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 更改受管资源内容，保持已有版本与外部接口。
- Input/output and state mapping: 管理 SQL 累加在清单尾端，同步声明原始内容摘要。
- Error and edge behavior: 静态验证全部摘要，物理重跑无版本漂移。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-CONFIG-001，复用受管路径和既有配置。
- Literal rule enforcement: Rule 7, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 追加第十四条脚本和其 SHA-256，保持前缀及顺序。
- Verification contribution: 逐一核对前 13 条与新脚本 SHA-256。
- After this file: repository-manifest 的 PLAN-REQ-006 边界纳入原提交。

#### File 4 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/egon-tianshu-persistence.yml`

- Purpose: 覆盖 PLAN-REQ-006 的 egon-tianshu-persistence 边界。
- Symbols: `egon-tianshu-persistence`
- Repository evidence: 现有 Phase 2 表已走 STANDARD_TENANT_ID。
- Dependencies and consumers: 单槽 PRIMARY、readiness 和拓扑升级。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 更改受管资源内容，保持已有版本与外部接口。
- Input/output and state mapping: 三张逻辑表路由到同一 public schema 的对应 t0 表。
- Error and edge behavior: 目标路由与上一版差集精确相等，旧配置仍用旧路径。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-CONFIG-001，复用受管路径和既有配置。
- Literal rule enforcement: Rule 7, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 新增仅三条同物理 PRIMARY 的 STANDARD_TENANT_ID 路由。
- Verification contribution: 确认升级拓扑的唯一路线差异是三条管理路由。
- After this file: egon-tianshu-persistence 的 PLAN-REQ-006 边界纳入原提交。

#### File 5 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressManagementPersistenceGuard.java`

- Purpose: 覆盖 PLAN-REQ-006 的 DdcTenantIngressManagementPersistenceGuard 边界。
- Symbols: `DdcTenantIngressManagementPersistenceGuard`
- Repository evidence: Phase 2 readiness 校验既有路由和表形状。
- Dependencies and consumers: Phase 2 route guard、物理 catalog 和 readiness Bean。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 保留现有启动根及 Bean 兼容约定，按上述依赖补齐该路径。
- Input/output and state mapping: 读取 JDBC 列与 pg_catalog 约束及触发器，检查必须存在的物理形状。
- Error and edge behavior: 缺少任一管理能力时明确启动失败。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-CONFIG-001，复用受管路径和既有配置。
- Literal rule enforcement: Rule 4, Rule 7, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 校验三张管理表、关键列、唯一键、约束和触发器。
- Verification contribution: 物理升级与启动路径复用相同守卫。
- After this file: DdcTenantIngressManagementPersistenceGuard 的 PLAN-REQ-006 边界纳入原提交。

#### File 6 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcDatabaseReadyValidator.java`

- Purpose: 覆盖 PLAN-REQ-006 的 DdcDatabaseReadyValidator 边界。
- Symbols: `DdcDatabaseReadyValidator`
- Repository evidence: 启动前已有命名 readiness Bean。
- Dependencies and consumers: 既有 readiness Bean、实际数据库连接与 manifest。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 保留现有启动根及 Bean 兼容约定，按上述依赖补齐该路径。
- Input/output and state mapping: 管理版本包含于 manifest 时，对三张新表执行同类启动验证。
- Error and edge behavior: 未执行显式升级的新二进制无法误进入 ready。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 4, Rule 7, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 注册管理持久化路由、物理表和最小迁移版本检验。
- Verification contribution: Admin 启动与管理迁移用例回归。
- After this file: DdcDatabaseReadyValidator 的 PLAN-REQ-006 边界纳入原提交。

#### File 7 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgrade.java`

- Purpose: 覆盖 PLAN-REQ-006 的 DdcI18nTopologyUpgrade 边界。
- Symbols: `DdcI18nTopologyUpgrade`
- Repository evidence: 现有拓扑协调器已负责公共与 Outbox 指纹提升。
- Dependencies and consumers: 已有 Phase 2 拓扑、当前路由和公共/Outbox 两份历史。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 按 UpgradePlan 比较旧和当前指纹，确认前驱只缺管理路由。
- Error and edge behavior: 旧路线、混合指纹、并发与可重复历史提升检查。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 7, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 为入口管理定义只解除三条新增路由的旧拓扑方案，保持其他升级模式。
- Verification contribution: 真实库升级验证历史一致、原子回滚与重复提升。
- After this file: DdcI18nTopologyUpgrade 的 PLAN-REQ-006 边界纳入原提交。

#### File 8 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcPersistenceMigrationCli.java`

- Purpose: 覆盖 PLAN-REQ-006 的 DdcPersistenceMigrationCli 边界。
- Symbols: `DdcPersistenceMigrationCli`
- Repository evidence: 既有 CLI 拥有受管 DDL、配置与锁。
- Dependencies and consumers: 现有配置加载、DDL runner、升级计划与管理 guard。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 从目标配置加载路线，受管 DDL 完成后推进两份 history。
- Error and edge behavior: 实际命令重试已提交 SQL 和待提升指纹。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-CONFIG-001，复用受管路径和既有配置。
- Literal rule enforcement: Rule 4, Rule 7, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 增加 upgrade-tenant-ingress-management 模式，验证指定前驱、追加受管迁移并原子提升两套历史。
- Verification contribution: 实际命令覆盖首次升级、半完成与重复运行。
- After this file: DdcPersistenceMigrationCli 的 PLAN-REQ-006 边界纳入原提交。

#### File 9 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressIntentPO.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-004 的 DdcTenantIngressIntentPO 边界。
- Symbols: `DdcTenantIngressIntentPO`
- Repository evidence: 现有持久类采用 EgonModel 和校验分组。
- Dependencies and consumers: 永久意图表及 intent 单向转换器。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 现有 Egon 审计模型承载 Host、原始定义、身份和栅栏。
- Error and edge behavior: 未确认的身份可空，永久键与既有身份由 SQL 冻结。
- Standards impact: MC-NAME-001、MC-MODEL-001、MC-VALID-001，采用现有 Java/Egon 模型结构。
- Literal rule enforcement: Rule 2, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 映射永久入口意图、原始命令、身份和 fence，校验 Insert/Persisted 形状。
- Verification contribution: 对真实 reserve、attach 和 fence 断言校验分组与约束。
- After this file: DdcTenantIngressIntentPO 的 PLAN-REQ-001, PLAN-REQ-004 边界纳入原提交。

#### File 10 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressDesiredPO.java`

- Purpose: 覆盖 PLAN-REQ-002, PLAN-REQ-005 的 DdcTenantIngressDesiredPO 边界。
- Symbols: `DdcTenantIngressDesiredPO`
- Repository evidence: 已接受文档引用已有配置版本，需保存原始字节。
- Dependencies and consumers: 接受服务、配置版本外键和 desired 转换器。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 规范材料与摘要固定，attempt 和 version 表达独立的受控进度。
- Error and edge behavior: 只有受控状态更新可越过不可变列保护。
- Standards impact: MC-NAME-001、MC-MODEL-001、MC-VALID-001，采用现有 Java/Egon 模型结构。
- Literal rule enforcement: Rule 2, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 映射 revision、changeId、摘要、材料及尝试状态。
- Verification contribution: 实际库可回读相同材料，每次状态变更受 CAS 约束。
- After this file: DdcTenantIngressDesiredPO 的 PLAN-REQ-002, PLAN-REQ-005 边界纳入原提交。

#### File 11 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressStepPO.java`

- Purpose: 覆盖 PLAN-REQ-003 的 DdcTenantIngressStepPO 边界。
- Symbols: `DdcTenantIngressStepPO`
- Repository evidence: 外部步骤需要短事务的永久回执。
- Dependencies and consumers: 步骤策略、唯一请求键和 step 转换器。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 请求摘要和互斥的成功回执或错误码对应 changeId、code、step。
- Error and edge behavior: PENDING、FAILED、SUCCEEDED 具有互斥结果形状。
- Standards impact: MC-NAME-001、MC-MODEL-001、MC-VALID-001，采用现有 Java/Egon 模型结构。
- Literal rule enforcement: Rule 2, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 映射复合请求身份、摘要、结果、失败码与 CAS 版本。
- Verification contribution: 验证成功不可覆盖和失败可重新尝试。
- After this file: DdcTenantIngressStepPO 的 PLAN-REQ-003 边界纳入原提交。

#### File 12 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressManagementBindingPO.java`

- Purpose: 覆盖 PLAN-REQ-004 的 DdcTenantIngressManagementBindingPO 边界。
- Symbols: `DdcTenantIngressManagementBindingPO`
- Repository evidence: Phase 2 已有运行绑定表与不可变身份触发器。
- Dependencies and consumers: 既有 Phase 2 唯一 Host 键和运行快照关系。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 映射原表中的环境、身份、Host 和撤销栅栏。
- Error and edge behavior: 仅真实已验证身份创建，旧绑定只允许 fence 和撤销状态变化。
- Standards impact: MC-NAME-001、MC-MODEL-001、MC-VALID-001，采用现有 Java/Egon 模型结构。
- Literal rule enforcement: Rule 2, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 映射管理侧所需的原绑定字段，复用相同物理表。
- Verification contribution: 实际事务联动两张表，已附加身份保持原值。
- After this file: DdcTenantIngressManagementBindingPO 的 PLAN-REQ-004 边界纳入原提交。

#### File 13 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressIntentBO.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-004 的 DdcTenantIngressIntentBO 边界。
- Symbols: `DdcTenantIngressIntentBO`
- Repository evidence: 仓库不向应用层暴露可变 PO。
- Dependencies and consumers: 管理服务、worker 和 intent 转换器。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 不可变视图保留原始摘要、键和当前数据版本。
- Error and edge behavior: 区分待验证真实身份与已有身份。
- Standards impact: MC-NAME-001、MC-MODEL-001、MC-VALID-001，采用现有 Java/Egon 模型结构。
- Literal rule enforcement: Rule 1, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 定义永久意图的不可变业务查询结果。
- Verification contribution: 回读保留、附加身份与 fence 更新结果。
- After this file: DdcTenantIngressIntentBO 的 PLAN-REQ-001, PLAN-REQ-004 边界纳入原提交。

#### File 14 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressDesiredBO.java`

- Purpose: 覆盖 PLAN-REQ-002, PLAN-REQ-005 的 DdcTenantIngressDesiredBO 边界。
- Symbols: `DdcTenantIngressDesiredBO`
- Repository evidence: 当前已接受 config revision 需要稳定投影。
- Dependencies and consumers: 发布、工作器和 desired 转换器。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 不可变视图携带配置修订和该记录的状态、尝试与版本。
- Error and edge behavior: 调用端可以重放并以版本核对当前状态。
- Standards impact: MC-NAME-001、MC-MODEL-001、MC-VALID-001，采用现有 Java/Egon 模型结构。
- Literal rule enforcement: Rule 1, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 定义规范字节、摘要、revision 和状态的不可变事实。
- Verification contribution: 验证当前 head 与过期 revision 的写入边界。
- After this file: DdcTenantIngressDesiredBO 的 PLAN-REQ-002, PLAN-REQ-005 边界纳入原提交。

#### File 15 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressStepBO.java`

- Purpose: 覆盖 PLAN-REQ-003 的 DdcTenantIngressStepBO 边界。
- Symbols: `DdcTenantIngressStepBO`
- Repository evidence: 重试需要取回步骤请求指纹与成功回执。
- Dependencies and consumers: 外部 owner 编排与 step 转换器。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 不可变视图携带请求摘要、步骤结果和 CAS 版本。
- Error and edge behavior: 成功结果不可用失败结果替代。
- Standards impact: MC-NAME-001、MC-MODEL-001、MC-VALID-001，采用现有 Java/Egon 模型结构。
- Literal rule enforcement: Rule 1, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 定义不可变的每步骤结果及 CAS 标识。
- Verification contribution: 重试读回成功回执，失败和版本冲突保留原事实。
- After this file: DdcTenantIngressStepBO 的 PLAN-REQ-003 边界纳入原提交。

#### File 16 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressIntentConverter.java`

- Purpose: 覆盖 PLAN-REQ-001 的 DdcTenantIngressIntentConverter 边界。
- Symbols: `DdcTenantIngressIntentConverter`
- Repository evidence: 模块已有 MapStruct 单向转换约定。
- Dependencies and consumers: DdcTenantIngressIntentPO 和工作器使用的 DdcTenantIngressIntentBO。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 从持久行作单向业务投影。
- Error and edge behavior: 真实仓库注入验证生成 Bean 与字段投影。
- Standards impact: MC-CONVERT-001、MC-BEAN-001，固定命名 Bean 与生成单向转换。
- Literal rule enforcement: Rule 3, Rule 4, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 生成从 intent PO 到 BO 的 BaseForwardConverter。
- Verification contribution: 实际 MP fixture 注入生成 Bean 并回读键与 fence。
- After this file: DdcTenantIngressIntentConverter 的 PLAN-REQ-001 边界纳入原提交。

#### File 17 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressDesiredConverter.java`

- Purpose: 覆盖 PLAN-REQ-002 的 DdcTenantIngressDesiredConverter 边界。
- Symbols: `DdcTenantIngressDesiredConverter`
- Repository evidence: 模块已有 MapStruct 单向转换约定。
- Dependencies and consumers: DdcTenantIngressDesiredPO 和工作器使用的 DdcTenantIngressDesiredBO。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 直接传递固定材料、摘要、状态和 CAS 标识。
- Error and edge behavior: 已接受字节和摘要直接投影。
- Standards impact: MC-CONVERT-001、MC-BEAN-001，固定命名 Bean 与生成单向转换。
- Literal rule enforcement: Rule 3, Rule 4, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 生成从 desired PO 到 BO 的 BaseForwardConverter。
- Verification contribution: 实际管理 fixture 回读原摘要与 revision。
- After this file: DdcTenantIngressDesiredConverter 的 PLAN-REQ-002 边界纳入原提交。

#### File 18 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressStepConverter.java`

- Purpose: 覆盖 PLAN-REQ-003 的 DdcTenantIngressStepConverter 边界。
- Symbols: `DdcTenantIngressStepConverter`
- Repository evidence: 模块已有 MapStruct 单向转换约定。
- Dependencies and consumers: DdcTenantIngressStepPO 和工作器使用的 DdcTenantIngressStepBO。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 传递回执、错误码及 CAS 版本给重试执行。
- Error and edge behavior: 回执、CAS 状态及失败码不改形。
- Standards impact: MC-CONVERT-001、MC-BEAN-001，固定命名 Bean 与生成单向转换。
- Literal rule enforcement: Rule 3, Rule 4, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 生成从 step PO 到 BO 的 BaseForwardConverter。
- Verification contribution: 实际管理 fixture 验证成功回执重放一致。
- After this file: DdcTenantIngressStepConverter 的 PLAN-REQ-003 边界纳入原提交。

#### File 19 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 的 DdcTenantIngressManagementMapper 边界。
- Symbols: `DdcTenantIngressManagementMapper`
- Repository evidence: MP Starter 通过命名 Mapper 处理显式租户条件。
- Dependencies and consumers: EgonColaMapper、同名 XML 与管理仓储。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 语义查询生成可判定投影，CAS 返回受影响行数。
- Error and edge behavior: 参数名称与 XML 一致，每个写入可检验受影响行数。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 1, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 声明意图、desired、步骤、绑定、快照及专属发布任务的查询和 CAS。
- Verification contribution: 实际命名 SQL 覆盖状态、回执、快照和旧 head。
- After this file: DdcTenantIngressManagementMapper 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 边界纳入原提交。

#### File 20 — `CREATE stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 的 DdcTenantIngressManagementMapper 边界。
- Symbols: `DdcTenantIngressManagementMapper`
- Repository evidence: 既有 config published_version 和 Phase 2 binding/snapshot 可复用。
- Dependencies and consumers: 命名 Mapper 参数、三个管理表、现有配置/任务/快照。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 更改受管资源内容，保持已有版本与外部接口。
- Input/output and state mapping: 按 owner、revision 锁 config head，按版本/attempt 替换对应状态。
- Error and edge behavior: 旧 head、fence 或 attempt 的回调拒绝写入，成功回执留存。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-CONFIG-001，复用受管路径和既有配置。
- Literal rule enforcement: Rule 2, Rule 6, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 绑定命名 SQL、原子 fence 更新、步进 CAS、任务条件和幂等封装。
- Verification contribution: 物理事务验证 key 冲突、回执冻结和任务栅栏。
- After this file: DdcTenantIngressManagementMapper 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 边界纳入原提交。

#### File 21 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 的 DdcTenantIngressManagementRepository 边界。
- Symbols: `DdcTenantIngressManagementRepository`
- Repository evidence: 调用方需要独立的语义持久化端口。
- Dependencies and consumers: 发布、工作器和基于 Egon 的本地实现。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 接收语义命令，回读不可变意图、desired 与步骤 BO。
- Error and edge behavior: 向工作流提供固定错误码和可判定的重放处理。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 1, Rule 3, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 定义不可变输入和专属仓库方法以保留、接受、附加身份、推进 fence、记录回执和封装快照。
- Verification contribution: 原有配置 DTO 继续使用，物理工作流回读专属进度。
- After this file: DdcTenantIngressManagementRepository 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 边界纳入原提交。

#### File 22 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 的 DdcTenantIngressManagementRepositoryImpl 边界。
- Symbols: `DdcTenantIngressManagementRepositoryImpl`
- Repository evidence: 现有 Egon 仓储支持命名额外 SQL、生成 ID 和已有本地事务。
- Dependencies and consumers: 命名 Mapper、转换器、租户上下文与原发布事务。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 依据前述状态映射保留该文件对调用方的既有边界。
- Input/output and state mapping: 短本地事务核对当前状态，有效回执封装为不可变 PREPARED。
- Error and edge behavior: 初次锁定空 intent；ADOPT 只匹配旧 binding 精确身份；当前版本封装后相同内容可重放。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 2, Rule 4, Rule 6, Rule 9, Rule 10, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 实现 owner/环境查询、短写事务限制、已有 binding 关联、CAS 和 PREPARED 封装。
- Verification contribution: 仓库正常、竞争、回退、重试、旧 fence 和容量。
- After this file: DdcTenantIngressManagementRepositoryImpl 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 边界纳入原提交。

#### File 23 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 的 DdcTenantIngressManagementPersistenceTest 边界。
- Symbols: `DdcTenantIngressManagementPersistenceTest`
- Repository evidence: Phase 2 fixture 已使用受管 DDL 与真实 MAIN/PRIMARY Mapper。
- Dependencies and consumers: 现有 PRIMARY fixture、实际管理 Mapper 和 DDL runner。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 历史步骤追加验收断言，复用现有测试接口。
- Input/output and state mapping: 写入永久事实后分别用 SQL 和仓库检查实际行。
- Error and edge behavior: 同时检查不可变事实和重放端点，旧 R 无法重新封装。
- Standards impact: MC-SCOPE-001、MC-TEST-001，必要依赖复用对应 Spring 或真实主库 fixture。
- Literal rule enforcement: Rule 2, Rule 9, Rule 10, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 验证永久保留、事务回退、并发冲突、成功保留、栅栏、失败重试与容量。
- Verification contribution: 验证回滚、唯一冲突、回执、过期 head、fence 与容量。
- After this file: DdcTenantIngressManagementPersistenceTest 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 边界纳入原提交。

#### File 24 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`

- Purpose: 覆盖 PLAN-REQ-004, PLAN-REQ-006 的 DdcTenantIngressPersistenceTest 边界。
- Symbols: `DdcTenantIngressPersistenceTest`
- Repository evidence: Phase 2 的单独受管 fixture 曾从清单尾部读其版本。
- Dependencies and consumers: Phase 2 受管脚本和真实 lease Mapper。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 历史步骤追加验收断言，复用现有测试接口。
- Input/output and state mapping: 从清单精确选择 Phase 2 历史，读取已有绑定/快照。
- Error and edge behavior: 在清单追加时继续执行实际 Phase 2 读取、权限及隔离。
- Standards impact: MC-SCOPE-001、MC-TEST-001，必要依赖复用对应 Spring 或真实主库 fixture。
- Literal rule enforcement: Rule 7, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 按版本精确选择 Phase 2 历史，并供管理用例复用本地主库 runner。
- Verification contribution: 确认加版本后 Phase 2 仍严格隔离租户与应用。
- After this file: DdcTenantIngressPersistenceTest 的 PLAN-REQ-004, PLAN-REQ-006 边界纳入原提交。

#### File 25 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgradeTest.java`

- Purpose: 覆盖 PLAN-REQ-006 的 DdcI18nTopologyUpgradeTest 边界。
- Symbols: `DdcI18nTopologyUpgradeTest`
- Repository evidence: 旧历史升级已运行物理公共和 Outbox schema。
- Dependencies and consumers: 原历史升级 fixture、持久化配置和迁移 CLI。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 历史步骤追加验收断言，复用现有测试接口。
- Input/output and state mapping: 真实 PRIMARY 中对比升级前后的 public 与 Outbox history。
- Error and edge behavior: 模拟 SQL 提交后的中间状态与指纹历史失败，验证重跑。
- Standards impact: MC-SCOPE-001、MC-TEST-001，必要依赖复用对应 Spring 或真实主库 fixture。
- Literal rule enforcement: Rule 7, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 增加 Phase 2 到入口管理的路线差异、原子历史提升和重复命令。
- Verification contribution: 核对升级模式相容、失败原子性和命令重跑。
- After this file: DdcI18nTopologyUpgradeTest 的 PLAN-REQ-006 边界纳入原提交。

#### File 26 — `CREATE docs/egon/plan/2026-12-02-tenant-ingress-phase3-persistence.md`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005, PLAN-REQ-006 的 2026-12-02-tenant-ingress-phase3-persistence 边界。
- Symbols: `2026-12-02-tenant-ingress-phase3-persistence`
- Repository evidence: 已批准的原简版计划与实际文件范围和验证命令。
- Dependencies and consumers: 历史源码提交、原授权和现行规范文档。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 历史文档作为执行记录随代码提交。
- Input/output and state mapping: 原执行记录迁入附录，旧地址依旧可查。
- Error and edge behavior: 历史执行证据保留，旧地址继续跳转。
- Standards impact: MC-SCOPE-001、MC-TEST-001、MC-BLOCKER-001，保留原审批与验证。
- Literal rule enforcement: Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 历史提交一并记录审批、结果和每条规则。当前文档修订通过 §2 与附录继续提供。
- Verification contribution: 比对 Git 中原证据与现行双向相对链接。
- After this file: 2026-12-02-tenant-ingress-phase3-persistence 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005, PLAN-REQ-006 边界纳入原提交。

- Verification command: `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressManagementPersistenceTest,DdcTenantIngressPersistenceTest,DdcI18nTopologyUpgradeTest,DdcTianshuDdlContractTest,DdcI18nUpgradeCliTest,DdcAdminContextSmokeTest,DdcTenantIngressScopeIsolationTest test`
- Validation working directory: /Users/mario/SelfProject/Stellar-Enclosure/tianshu-service 的独立临时 checkout
- Expected result: 物理候选 91 项通过，提交 7f71259 后回归 117 项通过。两次均零失败、零错误、零跳过。
- Failure returns to: 在 §8 对应门槛中检查原文件、实际 PostgreSQL fixture 或既有依赖。
- Completion criteria: §3 可观察行为、物理集成和精确范围通过，原提交结果保留在附录。
- Rollback: 新二进制启动前运行显式升级。DDL 受管执行和两套历史指纹提升分阶段提交，部分成功后按相同命令重跑。保留已经执行的历史和持久事实，应用切回需验证旧版本与路由的兼容性。在上线写入窗口观察被引用旧表的 ShareRowExclusiveLock，确认恢复路径和备份。生产延迟、WAL、复制和实际锁等待仅由部署验证承担。
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcTianshuDdlContractTest.java`, `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_002__tianshu_tenant_ingress_management.sql`, `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/repository-manifest.json`, `stellar-enclosure-tianshu-admin/src/main/resources/egon-tianshu-persistence.yml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressManagementPersistenceGuard.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcDatabaseReadyValidator.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgrade.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcPersistenceMigrationCli.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressIntentPO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressDesiredPO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressStepPO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressManagementBindingPO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressIntentBO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressDesiredBO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressStepBO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressIntentConverter.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressDesiredConverter.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/convertor/DdcTenantIngressStepConverter.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgradeTest.java`, `docs/egon/plan/2026-12-02-tenant-ingress-phase3-persistence.md`
- Commit: `feat(tianshu): persist tenant ingress management progress`，已提交 `7f7125920216e9e0c7fbc717a4e0e2de7cddf496`。

## 8. Test, Validation, and Quality Gates

| Gate/order | Working directory | Command or method | Scope | Expected result | Failure returns to | Requirements/runtime boundary |
| --- | --- | --- | --- | --- | --- | --- |
| RED | 独立历史基线 checkout | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTianshuDdlContractTest#tenantIngressManagementAddsOneManagedVersionAndThreeExactRoutes test` | 缺少能力的基线。 | 14 条脚本的断言在 7c970dd 只读到 13 条。 | 初始测试文件 | §3 的实现门槛。 |
| GREEN | 独立历史候选 checkout | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressManagementPersistenceTest,DdcTenantIngressPersistenceTest,DdcI18nTopologyUpgradeTest,DdcTianshuDdlContractTest,DdcI18nUpgradeCliTest,DdcAdminContextSmokeTest,DdcTenantIngressScopeIsolationTest test` | 组件、集成和物理库。 | 物理候选 91 项通过，提交 7f71259 后回归 117 项通过。两次均零失败、零错误、零跳过。 | 对应生产文件和 fixture | §3 全部。 |
| TEST-001 | 物理 PRIMARY fixture | `DdcTenantIngressManagementPersistenceTest`；沿用已有 UTC 时钟与持久化审计或消息。 | 时间语义和组件边界。 | 两阶段仓储、实际升级、历史失败回滚与重试均经本地物理库验证。容量、并发保留和旧版本回执由仓储用例覆盖。 | 原 §7 执行范围 | §4.9。 |
| Static | Tianshu repo | `git diff --check`、精确历史路径与当前 `validate_plan.py --strict`。 | 当前规范文档结构。 | 新 Plan 通过并保留原证据。 | 文档纠正 | 当前文档验收。 |

## 9. Migration, Compatibility, Rollout, and Rollback

新二进制启动前运行显式升级。DDL 受管执行和两套历史指纹提升分阶段提交，部分成功后按相同命令重跑。保留已经执行的历史和持久事实，应用切回需验证旧版本与路由的兼容性。在上线写入窗口观察被引用旧表的 ShareRowExclusiveLock，确认恢复路径和备份。生产延迟、WAL、复制和实际锁等待仅由部署验证承担。

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §4.2、§5.1 | Step 1 | 2, 9, 13, 16, 19, 20, 21, 22, 23, 26 | RED、GREEN、附录 | 同名跨 owner 冲突，绑定首次真实身份后不可更换。 |
| PLAN-REQ-002 | §4.2、§5.1 | Step 1 | 2, 10, 14, 17, 19, 20, 21, 22, 23, 26 | RED、GREEN、附录 | 只读已接受材料，拒绝旧 head 与非等价重放。 |
| PLAN-REQ-003 | §4.2、§5.1 | Step 1 | 2, 11, 15, 18, 19, 20, 21, 22, 23, 26 | RED、GREEN、附录 | 失败可重试，成功不可覆盖，CAS 拒绝并发过期写。 |
| PLAN-REQ-004 | §4.2 | Step 1 | 2, 9, 12, 13, 19, 20, 21, 22, 23, 24, 26 | RED、GREEN、附录 | PREPARED 原子写入，旧 fence 不续租，容量固定上限。 |
| PLAN-REQ-005 | §4.2、§5.1 | Step 1 | 2, 10, 14, 19, 20, 21, 22, 23, 26 | RED、GREEN、附录 | 保持 PUBLISHING、FAILED、SUPERSEDED，旧回调拒绝。 |
| PLAN-REQ-006 | §4.2、§7 T08 | Step 1 | 1, 2, 3, 4, 5, 6, 7, 8, 24, 25, 26 | RED、GREEN、附录 | 两套历史指纹原子提升，支持可恢复的重跑。 |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | 旧表 FK 短时锁与双历史提升的中间状态。 | 原 Step 1 | 历史本地回滚探针观察到被引用配置版本表锁。实际升级 fixture 验证重跑与历史失败原子回滚。 | 部署阶段负责人 | 保留 §9 的上线检查。 |
| RISK-002 | 原简版未满足最终结构校验。 | 原 Plan 路径和本文件 | 旧文件严格执行报告 40 项错误。 | 天枢文档执行者 | 记录原结果并以当前严格规范格式纠正。 |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

复核 §3 的验收行为和原提交文件职责，维持已经批准的实施决定。

### 12.2 Spec consistency

在原单物理 PRIMARY 上原子推进栅栏，固定已接受文档与成功回执，保留原发布任务和 PREPARED 快照。

### 12.3 Repository executability

历史范围由 Git 提交解析核对。当前更改仅在文档路径进行。

### 12.4 Test and release completeness

物理候选 91 项通过，提交 7f71259 后回归 117 项通过。两次均零失败、零错误、零跳过。 部署验证维持 §9 边界。

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | 沿用 Admin 的 config、migration、model、dao 和 repository 分层。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-REUSE-001 | Applicable | PASS | 使用 Egon MP Starter、ID 生成器、DDL Runner、既有 LOCAL TM 和历史指纹提升。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-DEP-001 | Applicable | PASS | 精确候选未修改 POM 或锁文件。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-NAME-001 | Applicable | PASS | PO、BO、Command、Mapper、Repository 和 Guard 角色对应各唯一职责。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-VALID-001 | Applicable | PASS | PO 字段使用 Insert/Persisted 分组和数据库形状约束，PG 测试覆盖有效写与唯一、不可变、状态约束拒绝。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-MODEL-001 | Applicable | PASS | 四个普通 PO 用 Lombok 和 EgonModel，三个不可变业务快照与命令用 record。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-CONVERT-001 | Applicable | PASS | 三个 MapStruct `BaseForwardConverter` 从 PO 单向投影 BO，实际 PG 测试注入生成 Bean。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-LOG-001 | Applicable | PASS | Repo 和 readiness Bean 使用 Slf4j，CLI 记录模式和路由指纹，日志路径未输出材料、密码或回执。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-BEAN-001 | Applicable | PASS | Repo 和 validator 保持显式 Bean 名、Lombok 构造注入、Autowired 和必要 Qualifier，编译及上下文通过。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-UTIL-001 | Applicable | PASS | 复用 JDK、Jackson、MP Starter 和既有 MVC/数据库类型处理。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-JSON-001 | Applicable | PASS | 任务 evidence 使用既有 Jackson JSONB handler，BO 的规范化字节由 text 与原始 SHA 约束保留。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-TIME-001 | Applicable | PASS | 审计精度采用 java.time Instant 微秒，任务保留现有 LocalDateTime 更新列，未引入日期运算或时区变更。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-CONFIG-001 | Applicable | PASS | application.yml 包含唯一共享 persistence 配置，三条路由在同一配置声明。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-PATTERN-001 | Applicable | PASS | Repo 是可替换语义端口，步骤和任务状态走直接 CAS，无额外框架。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-SCOPE-001 | Applicable | PASS | 26 条归属路径核对，旧 SQL、通用 DAO、调用方和 Phase 2 服务逻辑不改。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-TEST-001 | Applicable | PASS | RED 命中缺少 Phase 3。GREEN 91 项全过，核对迁移 SHA 与候选差异。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-BLOCKER-001 | Applicable | PASS | 夹具契约、MP 写入护栏、历史 Outbox 路由及复跑缺口均经 GREEN 关闭。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

面向调用方的 CQE、运行数据与语义由现有接口提供。单一 V20261202_002，保留前 13 份 SQL 的原始字节和历史。控制文档的 config 行先于 intent 锁。单写库执行永久全局键约束，应用层经短本地事务装配步骤。命名 XML 和已有 Egon MP Starter 是实际持久化路径。

## Backend generation and dependency evidence

原提交依赖已存在的 Spring、Egon 组件和模块局部实现。复用单 PRIMARY 和模型护栏。没有新增构建依赖，附录记载真实使用的组件、数据库和启动边界。

## Appendix A — 原始执行证据与结构纠正记录

以下各段来自 `7f7125920216e9e0c7fbc717a4e0e2de7cddf496` 中已提交的原简版，保留原实测结果及当时的代码和运行门槛。其历史 Manual Checks 与 Literal Rules 是原候选复核，当前规范 Plan 的格式校验另行执行。旧文档在最终审计阶段返回 40 项结构错误。在本次仅文档纠正中，重新核对精确历史路径、相对链接和两份新文件的严格格式。原有运行测试结论来自历史证据。

### 事务与 PostgreSQL 行为

- 意图表唯一约束为 `code`、`host`、`auth_host`。应用 Host 锁定入口域名 profile 和 code，认证 Host 由同一 host 派生，应用 code 拒绝 `auth-` 前缀。该单物理库保证这些索引的全局约束。索引承担接受阶段并发冲突检测，成本为每新保留键一次 B-tree 写入。应用层读意图仅按控制租户和环境，数据量受本轮 profile 限制。
- Desired 唯一键为 `(tenant_id,config_item_id,revision)` 与 `(tenant_id,change_id)`，外键引用现有精确配置版本。Step 唯一键为 `(tenant_id,change_id,code,step)`，引用对应 desired。SQL 为有明确等值路由的点读、锁、插入与 CAS。固定原文和摘要保留 UTF-8 字节，不将 PostgreSQL jsonb 重序列化当作权威字节。
- 接受事务按配置行、意图行稳定顺序执行。外部步骤位于事务外。后续封装快照先锁定并检查当前配置版本，再比较 desired/intent 的 CAS 状态。绑定与快照写入同一事务。失效的 Phase 2 行保留用于确认旧栅栏。
- `lockIntents` 在初次发布无行时返回空集合。并发发布先锁配置行。已接受版本提供小字段锁定投影，步骤写入只读取该投影。工作器在同一事务内核对任务 attempt，再调用步骤 CAS。历史回执以 changeId 一次批量读取。
- 保留已有 Phase 2 Host 时，只允许 ADOPT 指定其精确身份。意图继承运行绑定当前 fence 和 revoked，等待外部验证后再附加真实身份。移除应用也递增栅栏，即使 revoked 保持原值。
- 新 SQL 建表、函数和触发器，无旧表扫描与回填。外键声明对现有被引用表取短时锁，调用方仍须遵守现有升级锁和语句超时。新表普通 WAL 按既有恢复流程复制，未验证生产延迟或备库。持久事实无自动清理，现有 autovacuum 保持负责小范围状态更新产生的死元组。无新配置项、分区或扩展。
- 由新版本 CLI 在新实例启动前执行显式升级。新 SQL 和旧指纹历史先提交，已验证的两套历史指纹再在同一物理事务提升。中间状态重跑同一命令。保留全部旧 SQL 校验和及已写事实。回退应用版本需要保持历史指纹和路由兼容策略，禁止手工倒退指纹或删除永久保留键。

### 本地验证

- RED／GREEN 使用 Java 25、已缓存 Maven 依赖和独立 checkout。运行 `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressManagementPersistenceTest,DdcTenantIngressPersistenceTest,DdcI18nTopologyUpgradeTest,DdcTianshuDdlContractTest,DdcI18nUpgradeCliTest,DdcAdminContextSmokeTest,DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- PostgreSQL 18.3 使用现有 Phase 2 夹具的 loopback 与空库校验。测试命令启用 `TIANSHU_TENANT_INGRESS_PG_TEST`、`TIANSHU_CLOUD_UPGRADE_IT_ENABLED` 和 `TIANSHU_SERVICE_OBSERVATION_UPGRADE_IT_ENABLED`，分别提供本地 JDBC URL 或受保护的测试配置。独立数据库验证 MP 事务、包含 Outbox history 的物理主库升级与重复 CLI。正常路径覆盖已接受材料、真实身份及 PREPARED。竞争与失败覆盖全局唯一、写事务回退、成功保留、旧版本栅栏、失败重试、容量与旧 desired 拒绝。升级覆盖已提交 SQL 而尚未提升指纹的重跑。
- 验证精确路径 `git diff --check`、历史摘要、XML Mapper、Spring 注入、真实 PG 的实际通过/跳过数量。原始证据留在执行回执。候选通过独立 17 项 Manual Check 与 10 项 Literal Rule 后，以 `feat(tianshu): persist tenant ingress management progress` 路径限定提交。无远程推送。

### 执行复核

- RED 在 `7c970dd` 上运行 `DdcTianshuDdlContractTest#tenantIngressManagementAddsOneManagedVersionAndThreeExactRoutes`。一项测试因期望 14 条脚本而只找到 13 条失败。
- 迁移清单的前 13 条与 `7c970dd` 完全一致，14 条脚本逐一按实际字节核对 SHA-256。新增脚本摘要为 `6e4d1f839edbe64a65a6a1d543fe7147f09a8b0eabf8b05407d6af6f25d15d34`。
- 同一 PostgreSQL 事务的命名 Mapper INSERT 明确写入 `deleted_at = NULL`。模型护栏在实际持久化路径执行。配置版本夹具按既有约束写入 `manifest_json`，历史升级夹具应用现有 Outbox queue-member/lease 路由，以与当前受管组件一致。
- GREEN 在 `6bd91ea` 上使用同字节实现与测试执行，共 91 项通过，零失败、零错误、零跳过。六个数据库夹具验证两阶段 Repo、两阶段租户入口 CLI 和两个历史 CLI。历史 cloud 测试向升级过程注入历史更新失败，验证原有指纹保持一致并可续跑。
- PostgreSQL 18.3 的回滚探针确认新表声明外键会在被引用的 `ddc_config_version_t0` 上取得 `ShareRowExclusiveLock`。受管迁移应在写入窗口受控且可观察锁等待时执行。
- 运行或部署环境上的锁等待、数据规模、WAL 和备库回放没有在本计划验证。正式部署仍依赖平台批准、目标配置、备份与维护窗口。

#### Manual Checks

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

#### Literal Rules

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


### 当前文档纠正的精确范围

- `docs/egon/plan/2026-12-02-tenant-ingress-phase3-persistence.md`
- `docs/egon/plan/2026-12-02-tenant-ingress-phase3-worker.md`
- `docs/egon/plan/2026-12-02-04-00-tenant-ingress-phase3-persistence.md`
- `docs/egon/plan/2026-12-02-04-00-tenant-ingress-phase3-worker.md`

### 历史提交后的独立回归

在原持久化提交 7f71259 的隔离 checkout 上验证 117 项全部通过，零失败、零错误、零跳过，包含六个真实 PostgreSQL 18.3 夹具。该回归晚于原简版记录的 91 项候选验证。
