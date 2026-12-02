# Phase 3 租户入口 config-publisher 装配实施计划

| Field | Value |
| --- | --- |
| Document | 2026-12-02-04-00-tenant-ingress-phase3-worker.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 04:00 PST |
| Updated | 2026-12-02 04:00 PST |
| Owner | Tianshu Admin |
| Repository | tianshu-service |
| Scope | Phase 3 租户入口 config-publisher 装配 |
| Source Requirement | 已授权 Phase 3 §4.2、§5.1、§7 T08 |
| Baseline Revision | 38b4103ccc8cbc0035b258e7e771b64cf22da40b |
| Implements Spec | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9，审计时契约内容 dee6fb6eb0c01c91eef7287e87a8768a8cd2cea9 |
| Effective Specs | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [管理持久化](2026-12-02-04-00-tenant-ingress-phase3-persistence.md), [文档 intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md), [owner 材料](2026-12-02-02-25-tenant-ingress-phase3-owner-material.md), [编排](2026-12-02-02-41-tenant-ingress-phase3-orchestration.md) |
| Supersedes | [原简版执行计划](2026-12-02-tenant-ingress-phase3-worker.md) |
| Superseded By | None |
| Related Plans | [持久化工作流验收](2026-12-02-02-58-tenant-ingress-phase3-t08-persistence.md) |
| Implementation Revision | 4a13e4a09bc88dfa615cf6133ba3feef5c6a5099 |

## 1. Summary

给轻量 config-publisher 注册专属租户入口 Outbox 处理器，令 Admin 只校验该入队通道而由 Publisher 认领。 原简版计划在实施前获批并随交付提交。最终审计对原路径执行严格结构校验，复现 40 个文件名、元数据、章节与步骤结构错误。本次四文档纠正将原批准边界和验收证据规范化为 v6，旧地址成为兼容入口。§5 和 §7 记录原提交的范围与历史执行，代码、受管 SQL 及依赖无新改动。当前结构校验只对这次创建的规范版本成立。

## 2. Target Spec and Effective Design

### 2.1 Primary target

[租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) §4.2、§5.1、§7 T08。

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | 已批准的 Phase 3 | §4.2、§5.1、§7 T08 | 给轻量 config-publisher 注册专属租户入口 Outbox 处理器，令 Admin 只校验该入队通道而由 Publisher 认领。 |

### 2.3 Superseded or excluded content

其他部署进程、现有 Observer、数据源、数据库迁移及普通发布 HTTP 接口独立维护。此处部署凭证由既有投影路径提供。 本文件取代原简版的 Plan 角色，原证据保留在附录。

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §4.2 | 仅 Publisher 显式导入条件装配。 | 关闭态无入口 handler 或 SERVICE client，保留既有发布通道。 | Publisher import 与启用开关。 |
| PLAN-REQ-002 | §4.2、§7 T08 | 启用态准确注册入口通道并复用已有 PRIMARY 会话和事务。 | 真实上下文仅一个入口 handler，能提交和消费实际 Outbox 消息。 | 条件 configuration、命名 Mapper 和转换器。 |
| PLAN-REQ-003 | §4.2、§5.1 | 沿用守柄投影、既有授权客户端、固定发行方和运输绑定。 | 缺投影、权限绑定或发行方不符时启动拒绝。 | existing starter 工厂与本地校验。 |
| PLAN-REQ-004 | §4.2、§5.1 | 导入文档解析、材料读取、所有者回执和步骤分隔。 | 实际 handler 可重读主库；外部 HTTP 由事务外编排处理。 | Worker import、既有编排服务和事务。 |
| PLAN-REQ-005 | §4.2 | 完整 registry 仍支持入队验证，过滤入口及原生发布通道的认领。 | Admin claimDue 通道集合排除专属通道。 | Admin dispatch 权限范围。 |

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

有持久化、编排与 Outbox 生产接口，但实际 Publisher 未导入入口处理器，Admin 将该通道纳入通用认领。 先让现有门槛复现具体缺口，再按 §7 逐文件交付。开启后实际 Publisher 注册一个入口 handler。关闭时保持原有消费行为，Admin 完整 registry 与认领通道限制各自生效。

### 4.2 Test-first strategy

历史 RED checkout 为 `7f7125920216e9e0c7fbc717a4e0e2de7cddf496`。基线 4 项中 2 项按预期失败，分别缺显式导入和错误认领。 后续物理集成用同模块现有 fixture 验证。

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | [管理持久化](2026-12-02-04-00-tenant-ingress-phase3-persistence.md), [文档 intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md), [owner 材料](2026-12-02-02-25-tenant-ingress-phase3-owner-material.md), [编排](2026-12-02-02-41-tenant-ingress-phase3-orchestration.md) | 独立所有者服务及其他模块。 | 同一 Maven target 及 §5 文件。 | 使用独立 checkout 与一次性 PRIMARY。 |

### 4.4 Commit boundaries

原版本作为一个可构建且可独立核查的提交，包含 §5 的 6 条精确路径。当前纠正只更新两份规范 Plan 和两份兼容入口。原版本及测试结论以其 Git 记录为准。

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- |
| Publisher 条件装配 | Required §4.2、§5.1、§7 T08 | intake、持久化、材料和编排。 | 用现有接口落实准确注册一个入口处理器。 | 复用既有的进程、表关系或事务。 | 真实 Publisher 启动和 Outbox wakeup作为验收门槛。 |
| SERVICE 客户端 | Required §4.2、§5.1、§7 T08 | 既有守柄 starter 与受管投影。 | 用现有接口落实专属 OAuth2 client 和启动校验。 | 复用既有的进程、表关系或事务。 | 缺投影或不满足固定发行方作为验收门槛。 |
| Admin 认领边界 | Required §4.2、§5.1、§7 T08 | 组件完整注册及专属 CHANNEL 常量。 | 用现有接口落实通用 Admin 精确认领范围。 | 复用既有的进程、表关系或事务。 | 原 claim registry 包含入口通道作为验收门槛。 |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| Publisher 条件装配 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-004 | 真实 Publisher 启动和 Outbox wakeup | intake、持久化、材料和编排 | 准确注册一个入口处理器 | 入口发布与交付工作流 | Step 1 |
| SERVICE 客户端 | PLAN-REQ-003 | 缺投影或不满足固定发行方 | 既有守柄 starter 与受管投影 | 专属 OAuth2 client 和启动校验 | 入口发布与交付工作流 | Step 1 |
| Admin 认领边界 | PLAN-REQ-005 | 原 claim registry 包含入口通道 | 组件完整注册及专属 CHANNEL 常量 | 通用 Admin 精确认领范围 | 入口发布与交付工作流 | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| 配置与请求客户端 | ProjectedClientRegistrationRepository、IdpStarterAutoConfiguration、IdpServiceOAuth2Client | §4.2、§5.1、§7 T08 | 复用 projected registrations 和本地授权验证。 | Step 1, MC-ARCH-001, MC-REUSE-001 |
| 交付 | 已有 Admin 与 Publisher 根、入口 delivery handler | §4.2、§5.1、§7 T08 | 原技术重试、死信、认领及渠道校验。 | Step 1, MC-ARCH-001, MC-REUSE-001 |
| 持久化 | 已有命名管理 Mapper、ddcNativeRolloutTransactionTemplate 与 ddcPublishClock | §4.2、§5.1、§7 T08 | 同 PRIMARY 和短事务。 | Step 1, MC-ARCH-001, MC-REUSE-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| 配置与请求客户端 | Spring Boot Binder、守柄 starter 和 OAuth2 | ProjectedClientRegistrationRepository、IdpStarterAutoConfiguration、IdpServiceOAuth2Client | 复用 projected registrations 和本地授权验证 | Reuse | 原提交无新增依赖，专属代码见 §7。 | Step 1, MC-REUSE-001, MC-DEP-001 |
| 交付 | 组件 Outbox DeliveryHandlerRegistry 和 dispatcher | 已有 Admin 与 Publisher 根、入口 delivery handler | 原技术重试、死信、认领及渠道校验 | Reuse | 原提交无新增依赖，专属代码见 §7。 | Step 1, MC-REUSE-001, MC-DEP-001 |
| 持久化 | SqlSessionTemplate、生成的 MapStruct Bean 和 LOCAL TM | 已有命名管理 Mapper、ddcNativeRolloutTransactionTemplate 与 ddcPublishClock | 同 PRIMARY 和短事务 | Reuse | 原提交无新增依赖，专属代码见 §7。 | Step 1, MC-REUSE-001, MC-DEP-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §4.2、§5.1、§7 T08 | 类名对应 Spring Configuration、现有 Mapper/Repository、测试角色。 | §7 精确路径 | 类名对应 Spring Configuration、现有 Mapper/Repository、测试角色。 | MC-NAME-001 | Step 1 | PASS |
| Rule 2 | §4.2、§5.1、§7 T08 | 启用态校验配置及绑定，控制 owner 由已校验的配置类提供，消息验证归 handler。 | §7 精确路径 | 启用态校验配置及绑定，控制 owner 由已校验的配置类提供，消息验证归 handler。 | MC-VALID-001 | Step 1 | PASS |
| Rule 3 | §4.2、§5.1、§7 T08 | 复用 Egon 和 MapStruct 三种单向转换，无新增数据类或手工表示转换。 | §7 精确路径 | 复用 Egon 和 MapStruct 三种单向转换，无新增数据类或手工表示转换。 | MC-MODEL-001 | Step 1 | PASS |
| Rule 4 | §4.2、§5.1、§7 T08 | 通过命名 Bean factories 与 Qualifier 接入，Slf4j 输出不含机密。 | §7 精确路径 | 通过命名 Bean factories 与 Qualifier 接入，Slf4j 输出不含机密。 | MC-BEAN-001 | Step 1 | PASS |
| Rule 5 | §4.2、§5.1、§7 T08 | 未引入工具依赖，复用 SDK 和已有测试工具。 | §7 精确路径 | 未引入工具依赖，复用 SDK 和已有测试工具。 | MC-UTIL-001 | Step 1 | PASS |
| Rule 6 | §4.2、§5.1、§7 T08 | 事件仍由组件 Jackson 序列化，实际 PostgreSQL 交付证实兼容。 | §7 精确路径 | 事件仍由组件 Jackson 序列化，实际 PostgreSQL 交付证实兼容。 | MC-JSON-001 | Step 1 | PASS |
| Rule 7 | §4.2、§5.1、§7 T08 | 复用公共配置与工作负载现有开关，无新增 profile 键。 | §7 精确路径 | 复用公共配置与工作负载现有开关，无新增 profile 键。 | MC-CONFIG-001 | Step 1 | PASS |
| Rule 9 | §4.2、§5.1、§7 T08 | 条件装配限定变化点，给原有消息 SPI 注册单一合适的处理器。 | §7 精确路径 | 条件装配限定变化点，给原有消息 SPI 注册单一合适的处理器。 | MC-PATTERN-001 | Step 1 | PASS |
| Rule 10 | §4.2、§5.1、§7 T08 | Clock 与 Instant 继续提供同一 UTC 时间语义，无日期库变更。 | §7 精确路径 | Clock 与 Instant 继续提供同一 UTC 时间语义，无日期库变更。 | MC-TIME-001 | Step 1 | PASS |
| Rule 11 | §4.2、§5.1、§7 T08 | 既有三层结构、MP Mapper、同一个数据库和事务管理器、组件 Outbox 均通过模块验证。 | §7 精确路径 | 既有三层结构、MP Mapper、同一个数据库和事务管理器、组件 Outbox 均通过模块验证。 | MC-ARCH-001 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Required

| Time ID | Fields/symbols | Semantics | Java/runtime type | Storage policy | Wire policy | Business zone source | Display zone source | Boundary / DST rules | Precision / Clock | Compatibility | Verification |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TIME-001 | ddcPublishClock、实际入口事件 occurredAt | Occurred instant | Instant | Not persisted | UTC Z | Not applicable: 绝对事件时刻 | Not applicable: 内部协议 | 现有事件流按相同时刻序列化 | 沿用 ddcPublishClock 和现有 Outbox codec | 装配直接复用现有 UTC Clock，无新列或日期转换 | Step 1, TEST-001 |

## 5. Change File Tree

以下为历史提交的精确路径和操作，其中旧简版 Plan 作为当时的执行记录纳入提交。本次文档规范化的四路径另见附录。

- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcTenantIngressWorkerApplicationTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/config/DdcAdminOutboxDispatchConfigurationTest.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressWorkerConfiguration.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcConfigWorkerApplicationConfiguration.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcAdminOutboxDispatchConfiguration.java`
- CREATE `docs/egon/plan/2026-12-02-tenant-ingress-phase3-worker.md`

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

命中缺口的基线为 `7f7125920216e9e0c7fbc717a4e0e2de7cddf496`，原提交直接父版本为 `38b4103ccc8cbc0035b258e7e771b64cf22da40b`。原候选和已提交 HEAD 的执行成果见附录。

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| 本地执行环境 | Java 25、本地依赖缓存和一次性 PostgreSQL 18.3 loopback。启用 TIANSHU_TENANT_INGRESS_WORKER_PG_TEST，提供现有 fixture 格式的本地 JDBC URL、虚拟凭证投影和 loopback Kubernetes 目标。 | 不接入部署集群。 | 实际 Spring、MP 和受管 PRIMARY。 |
| 静态回归 | `git diff --check` 及 §8 命令 | 只验证约定路径。 | 模块与当前源。 |

### 6.3 Immutable constraints and approved decisions

保留已有 provisioning 开关、投影凭证、固定 issuer、本地验证、现有短 LOCAL 写入事务和 Outbox 技术处理。启动不调用 owner HTTP，远端操作沿用编排现有事务外边界。Admin 完整 registry 保持入队校验。

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | 规范文档保留原提交文件顺序与实际范围。 | 原提交 `4a13e4a09bc88dfa615cf6133ba3feef5c6a5099` 和原简版。 | 保留原接受边界与复核结果。 | 通过 Git 清单与原证据逐项核对。 |
| PLAN-CLAR-002 | 保持部署验收为独立边界。 | 本地真实 Spring 上下文证明缺投影及发行方不符均明确失败，实际装配通过受管主库交付。 | 本地工作仍按已有物理 fixture 验证。 | §9 记录上线检查。 |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Phase 3 租户入口 config-publisher 装配

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005
- Dependencies: [管理持久化](2026-12-02-04-00-tenant-ingress-phase3-persistence.md), [文档 intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md), [owner 材料](2026-12-02-02-25-tenant-ingress-phase3-owner-material.md), [编排](2026-12-02-02-41-tenant-ingress-phase3-orchestration.md)
- Baseline state: 有持久化、编排与 Outbox 生产接口，但实际 Publisher 未导入入口处理器，Admin 将该通道纳入通用认领。
- Observable outcome: 开启后实际 Publisher 注册一个入口 handler。关闭时保持原有消费行为，Admin 完整 registry 与认领通道限制各自生效。
- End state: 已于 `4a13e4a09bc88dfa615cf6133ba3feef5c6a5099` 实施，附录保留原本地交付证据。
- Test-first gate: Required — 基线 4 项中 2 项按预期失败，分别缺显式导入和错误认领。
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcTenantIngressWorkerApplicationTest.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 的 DdcTenantIngressWorkerApplicationTest 边界。
- Symbols: `DdcTenantIngressWorkerApplicationTest`
- Repository evidence: 实际 Publisher 根缺入口装配，已有 worker fixture 可使用本地受管 PostgreSQL。
- Dependencies and consumers: 实际 Publisher 根、SERVICE 投影、PostgreSQL 和组件 Outbox。
- Why now: 先证明基线缺口，再接通实现。
- Contract/signature changes: 历史步骤追加验收断言，复用现有测试接口。
- Input/output and state mapping: 功能打开时真实 handler 接收已提交 wakeup，当前 head 缺失时技术交付成功。
- Error and edge behavior: 缺投影、发行方冲突和 classpath 扫描边界拒绝，打开时登记精确 handler。
- Standards impact: MC-SCOPE-001、MC-TEST-001，必要依赖复用对应 Spring 或真实主库 fixture。
- Literal rule enforcement: Rule 2, Rule 4, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 先验证导入元数据和启用条件，再运行实际 Publisher off/on 上下文和 Outbox 技术交付。
- Verification contribution: RED 缺少 import，GREEN 启用、关闭、缺投影、错误发行方和真实交付。
- After this file: DdcTenantIngressWorkerApplicationTest 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 边界纳入原提交。

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/config/DdcAdminOutboxDispatchConfigurationTest.java`

- Purpose: 覆盖 PLAN-REQ-005 的 DdcAdminOutboxDispatchConfigurationTest 边界。
- Symbols: `DdcAdminOutboxDispatchConfigurationTest`
- Repository evidence: 现有 claimDue 回归可验证 registry 与认领的差别。
- Dependencies and consumers: 现有测试 registry 与组件 claimDue。
- Why now: 先证明基线缺口，再接通实现。
- Contract/signature changes: 历史步骤追加验收断言，复用现有测试接口。
- Input/output and state mapping: 完整 registry 包含入口，过滤后的 claimDue 不取该通道。
- Error and edge behavior: RED 命中入口被误认领；GREEN 保留完整入队验证。
- Standards impact: MC-SCOPE-001、MC-TEST-001，必要依赖复用对应 Spring 或真实主库 fixture。
- Literal rule enforcement: Rule 2, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 在完整 registry 增加入口 handler 并检查 Admin 认领仅包含业务通道。
- Verification contribution: 基线复现 Admin 误认领，候选再回归原生和普通通道。
- After this file: DdcAdminOutboxDispatchConfigurationTest 的 PLAN-REQ-005 边界纳入原提交。

#### File 3 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressWorkerConfiguration.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 的 DdcTenantIngressWorkerConfiguration 边界。
- Symbols: `DdcTenantIngressWorkerConfiguration`
- Repository evidence: 已有 lite Publisher 配置使用显式 imports、SqlSessionTemplate、UTC 时钟和 LOCAL TM。
- Dependencies and consumers: 守柄投影仓储、starter 工厂、原 Mapper、转换器和入口编排。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 保留现有启动根及 Bean 兼容约定，按上述依赖补齐该路径。
- Input/output and state mapping: 按开启条件创建 SERVICE client 并在同会话注册管理 Mapper 与转换器。
- Error and edge behavior: 启用验证投影、endpoint、固定 issuer 与 registration；启动不获取远端 token。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 添加开启条件、必要 parser/material/handler imports、命名 Mapper 及三个生成转换器。基于实际守柄 starter 工厂复用 SERVICE 投影。
- Verification contribution: 实际 Publisher 证明命名注入，编排用例验证 HTTP 在 SQL 事务外。
- After this file: DdcTenantIngressWorkerConfiguration 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 边界纳入原提交。

#### File 4 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcConfigWorkerApplicationConfiguration.java`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-004 的 DdcConfigWorkerApplicationConfiguration 边界。
- Symbols: `DdcConfigWorkerApplicationConfiguration`
- Repository evidence: 现有 Publisher 根按白名单显式导入应用服务。
- Dependencies and consumers: Publisher lite 根、autoconfiguration 白名单和独立 Observer。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 保留现有启动根及 Bean 兼容约定，按上述依赖补齐该路径。
- Input/output and state mapping: 根导入入口配置，运行依赖按既有 provisioning 开关装配。
- Error and edge behavior: 关闭态保留已有本地发布行为，启用态装载入口 channel。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 4, Rule 7, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 在现有 import 表加入条件配置，沿用 worker 根和 Observer 边界。
- Verification contribution: 启动元数据和真实上下文证实开关两态。
- After this file: DdcConfigWorkerApplicationConfiguration 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-004 边界纳入原提交。

#### File 5 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcAdminOutboxDispatchConfiguration.java`

- Purpose: 覆盖 PLAN-REQ-005 的 DdcAdminOutboxDispatchConfiguration 边界。
- Symbols: `DdcAdminOutboxDispatchConfiguration`
- Repository evidence: 生产者 registry 当前也供 Admin dispatcher 认领。
- Dependencies and consumers: 命名 Admin dispatcher、完整 registry 与两个专属通道常量。
- Why now: 在对应前置定义后完成此处依赖并供后续执行。
- Contract/signature changes: 保留现有启动根及 Bean 兼容约定，按上述依赖补齐该路径。
- Input/output and state mapping: Admin dispatcher 获取过滤 registry，Outbox 生产端仍按完整 registry 校验。
- Error and edge behavior: Admin 继续处理普通业务通道，入口消息属于已开启的 Publisher。
- Standards impact: MC-ARCH-001、MC-REUSE-001、MC-BEAN-001，复用已命名的本地职责和依赖。
- Literal rule enforcement: Rule 4, Rule 9, Rule 11。按本文件的命名、依赖与具体验证执行。
- Required change: 在认领排除集合中追加准确入口 CHANNEL 常量，完整 registry 保留给入队校验。
- Verification contribution: 直接检查 claimDue 通道验证 Admin 消费边界。
- After this file: DdcAdminOutboxDispatchConfiguration 的 PLAN-REQ-005 边界纳入原提交。

#### File 6 — `CREATE docs/egon/plan/2026-12-02-tenant-ingress-phase3-worker.md`

- Purpose: 覆盖 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 的 2026-12-02-tenant-ingress-phase3-worker 边界。
- Symbols: `2026-12-02-tenant-ingress-phase3-worker`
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
- After this file: 2026-12-02-tenant-ingress-phase3-worker 的 PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005 边界纳入原提交。

- Verification command: `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressWorkerApplicationTest,DdcAdminOutboxDispatchConfigurationTest,DdcConfigWorkerApplicationTest,DdcTenantIngressProvisioningServiceTest,DdcTenantIngressDeliveryHandlerTest clean test`
- Validation working directory: /Users/mario/SelfProject/Stellar-Enclosure/tianshu-service 的独立临时 checkout
- Expected result: 38b4103 加入六条候选路径的干净构建通过 39 项，零失败、错误、跳过。
- Failure returns to: 在 §8 对应门槛中检查原文件、实际 PostgreSQL fixture 或既有依赖。
- Completion criteria: §3 可观察行为、物理集成和精确范围通过，原提交结果保留在附录。
- Rollback: 开启前完成持久化计划的受管升级和真实投影配置。失败时保留既有关闭配置，已接受 desired 与待交付消息留存。装配计划不负责改变已有迁移、数据库拓扑、凭证或消息 schema。部署验证时观察真实工作负载启动和通道交付。
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcTenantIngressWorkerApplicationTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/config/DdcAdminOutboxDispatchConfigurationTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressWorkerConfiguration.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcConfigWorkerApplicationConfiguration.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcAdminOutboxDispatchConfiguration.java`, `docs/egon/plan/2026-12-02-tenant-ingress-phase3-worker.md`
- Commit: `feat(tianshu): wire tenant ingress config publisher worker`，已提交 `4a13e4a09bc88dfa615cf6133ba3feef5c6a5099`。

## 8. Test, Validation, and Quality Gates

| Gate/order | Working directory | Command or method | Scope | Expected result | Failure returns to | Requirements/runtime boundary |
| --- | --- | --- | --- | --- | --- | --- |
| RED | 独立历史基线 checkout | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressWorkerApplicationTest,DdcAdminOutboxDispatchConfigurationTest test` | 缺少能力的基线。 | 基线 4 项中 2 项按预期失败，分别缺显式导入和错误认领。 | 初始测试文件 | §3 的实现门槛。 |
| GREEN | 独立历史候选 checkout | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressWorkerApplicationTest,DdcAdminOutboxDispatchConfigurationTest,DdcConfigWorkerApplicationTest,DdcTenantIngressProvisioningServiceTest,DdcTenantIngressDeliveryHandlerTest clean test` | 组件、集成和物理库。 | 38b4103 加入六条候选路径的干净构建通过 39 项，零失败、错误、跳过。 | 对应生产文件和 fixture | §3 全部。 |
| TEST-001 | 物理 PRIMARY fixture | `DdcTenantIngressWorkerApplicationTest`；沿用已有 UTC 时钟与持久化审计或消息。 | 时间语义和组件边界。 | 验证启用与关闭、Admin 精确认领、缺投影、错误发行方以及实际技术消息达到 SUCCEEDED。 | 原 §7 执行范围 | §4.9。 |
| Static | Tianshu repo | `git diff --check`、精确历史路径与当前 `validate_plan.py --strict`。 | 当前规范文档结构。 | 新 Plan 通过并保留原证据。 | 文档纠正 | 当前文档验收。 |

## 9. Migration, Compatibility, Rollout, and Rollback

开启前完成持久化计划的受管升级和真实投影配置。失败时保留既有关闭配置，已接受 desired 与待交付消息留存。装配计划不负责改变已有迁移、数据库拓扑、凭证或消息 schema。部署验证时观察真实工作负载启动和通道交付。

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §4.2 | Step 1 | 1, 3, 4, 6 | RED、GREEN、附录 | 关闭态无入口 handler 或 SERVICE client，保留既有发布通道。 |
| PLAN-REQ-002 | §4.2、§7 T08 | Step 1 | 1, 3, 4, 6 | RED、GREEN、附录 | 真实上下文仅一个入口 handler，能提交和消费实际 Outbox 消息。 |
| PLAN-REQ-003 | §4.2、§5.1 | Step 1 | 1, 3, 6 | RED、GREEN、附录 | 缺投影、权限绑定或发行方不符时启动拒绝。 |
| PLAN-REQ-004 | §4.2、§5.1 | Step 1 | 1, 3, 4, 6 | RED、GREEN、附录 | 实际 handler 可重读主库；外部 HTTP 由事务外编排处理。 |
| PLAN-REQ-005 | §4.2 | Step 1 | 2, 5, 6 | RED、GREEN、附录 | Admin claimDue 通道集合排除专属通道。 |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | 缺投影或固定发行方不一致导致启用实例启动失败。停用时入口消息可能等待工作器恢复。 | 原 Step 1 | 本地真实 Spring 上下文证明缺投影及发行方不符均明确失败，实际装配通过受管主库交付。 | 部署阶段负责人 | 保留 §9 的上线检查。 |
| RISK-002 | 原简版未满足最终结构校验。 | 原 Plan 路径和本文件 | 旧文件严格执行报告 40 项错误。 | 天枢文档执行者 | 记录原结果并以当前严格规范格式纠正。 |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

复核 §3 的验收行为和原提交文件职责，维持已经批准的实施决定。

### 12.2 Spec consistency

开启后实际 Publisher 注册一个入口 handler。关闭时保持原有消费行为，Admin 完整 registry 与认领通道限制各自生效。

### 12.3 Repository executability

历史范围由 Git 提交解析核对。当前更改仅在文档路径进行。

### 12.4 Test and release completeness

38b4103 加入六条候选路径的干净构建通过 39 项，零失败、错误、跳过。 部署验证维持 §9 边界。

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | 保留 Admin 三层和两个明确定义的轻量 worker roots。扫描测试覆盖普通 Admin。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-REUSE-001 | Applicable | PASS | 使用 Shoubing projected credentials、现有 Manager 工厂、Outbox 注册和已有 LOCAL TM。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-DEP-001 | Applicable | PASS | 候选六条路径中无 POM。集成测试沿用模块既有 Awaitility。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-NAME-001 | Applicable | PASS | 装配类、Mapper、转换器和 Bean 均沿用已有职责命名。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-VALID-001 | Applicable | PASS | 已有 endpoint 属性校验、Spring Binder 严格绑定与本地凭证校验。测试覆盖负向绑定和真实启用。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-MODEL-001 | Not applicable | N/A | 装配路径未新建数据载体或持久化实体。 | 该类装配接入现有数据对象，原提交没有新持久化模型。 | 见 §8 与附录的原执行记录。 |
| MC-CONVERT-001 | Applicable | PASS | Worker 实例化已有三种 MapStruct BaseForwardConverter 拓展，真实上下文验证限定 Bean。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-LOG-001 | Applicable | PASS | Worker 与 Admin 使用 Slf4j，记录启用事实和通道数量，无凭证或消息体字段。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-BEAN-001 | Applicable | PASS | 显式 Bean 名及限定注入，实际启动验证作用域。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-UTIL-001 | Applicable | PASS | 复用 JDK、Spring 及既有 Starter API，未加入自写凭证解析。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-JSON-001 | Applicable | PASS | 使用现有 `jacksonObjectMapper` 与投影仓储，真实消息体经现有 Outbox codec 验证。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-TIME-001 | Applicable | PASS | 复用 UTC 发布 Clock，fixture 事件使用 Instant，保留既有短事务配置。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-CONFIG-001 | Applicable | PASS | 同一 provisioning 键控制 worker 注册，复用现有守柄属性，不添加 profile 专属键。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-PATTERN-001 | Applicable | PASS | 通过现有 Handler SPI 与 lite imports 注册工作职责。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-SCOPE-001 | Applicable | PASS | 限定两类启动装配、Admin 通道限制、两份测试及本计划。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-TEST-001 | Applicable | PASS | RED 精确复现两处缺口，真实 PostgreSQL 上下文与事件交付通过。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |
| MC-BLOCKER-001 | Applicable | PASS | 真实 handler 和编排器参与集成，临时开发替身已移出测试 checkout。 | 沿用原候选的源与验证证据，对照 §7 与附录复核。 | 见 §8 与附录的原执行记录。 |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

面向调用方的 CQE、运行数据与语义由现有接口提供。保留已有 provisioning 开关、投影凭证、固定 issuer、本地验证、现有短 LOCAL 写入事务和 Outbox 技术处理。启动不调用 owner HTTP，远端操作沿用编排现有事务外边界。Admin 完整 registry 保持入队校验。

## Backend generation and dependency evidence

原提交依赖已存在的 Spring、Egon 组件和模块局部实现。复用 projected registrations 和本地授权验证。没有新增构建依赖，附录记载真实使用的组件、数据库和启动边界。

## Appendix A — 原始执行证据与结构纠正记录

以下各段来自 `4a13e4a09bc88dfa615cf6133ba3feef5c6a5099` 中已提交的原简版，保留原实测结果及当时的代码和运行门槛。其历史 Manual Checks 与 Literal Rules 是原候选复核，当前规范 Plan 的格式校验另行执行。旧文档在最终审计阶段返回 40 项结构错误。在本次仅文档纠正中，重新核对精确历史路径、相对链接和两份新文件的严格格式。原有运行测试结论来自历史证据。

### 复用与事务

- 使用部署现有守柄服务客户端、投影、传输和 authority 配置。用 `ProjectedClientRegistrationRepository` 读取受管凭证，调用 `IdpStarterAutoConfiguration.idpOAuth2AuthorizedClientManager` 创建既有授权管理器，再调用 `IdpServiceOAuth2Client.createConfigured`。使用两端已配置的登记项和固定 issuer，在启动时仅调用本地 `authorizationKey` 校验。避免引入守柄入站资源服务器装配。
- 复用 `ddcNativeRolloutTransactionTemplate`，由编排器明确区分主库锁定/CAS 与远端步骤。现有 Outbox dispatcher 负责认领、交付、重试和死信。测试检查控件装配与注册，编排器的事务边界测试覆盖实际调用端口执行时无事务。
- 所有新增配置沿用同一个 provisioning 开关和既有守柄键。启动开关缺省继续为关闭。开启前运营配置需提供真实投影、精确 owner endpoints 以及已完成的天枢迁移历史。失败恢复可保持功能关闭并保留持久 desired 和消息。

### 执行门槛

使用 Java 25、本地缓存依赖及独立 checkout。通过本地 PostgreSQL 18.3 受管 schema 和投影文件启动真实 Publisher 的启用与禁用上下文。验证关闭、启用并注册准确 Outbox 通道、缺失投影及发行方不一致时拒绝、Observer 与 Admin 扫描和认领边界。测试经组件 Transactional Outbox 提交一条无当前 desired 的有效事件，观察真实处理器读取主库并完成技术交付。验证 `DdcConfigWorkerApplicationTest`、`DdcAdminOutboxDispatchConfigurationTest` 与编排测试。核对 17 项 Manual Check、10 项 Literal Rule、精确路径和 `git diff --check` 后提交 `feat(tianshu): wire tenant ingress config publisher worker`。

### 执行复核

- 最终编译基线为编排提交 `38b4103`。在隔离 checkout 启用 `TIANSHU_TENANT_INGRESS_WORKER_PG_TEST` 并提供符合测试名约束的 loopback JDBC URL。
- 聚焦命令为 `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressWorkerApplicationTest,DdcAdminOutboxDispatchConfigurationTest,DdcConfigWorkerApplicationTest,DdcTenantIngressProvisioningServiceTest,DdcTenantIngressDeliveryHandlerTest -Dsurefire.failIfNoSpecifiedTests=false clean test`。
- RED 在 `7f71259` 上执行两个测试类。基线共 4 项、2 项预期失败，分别命中 Publisher 缺少装配导入与 Admin 认领入口通道。
- 真实 Publisher 的测试配置使用与应用相同的 Mapper 路径和部署使用的 Outbox 队列路由。Fixture 从空 loopback PRIMARY 运行受管迁移，为本地 OAuth 配置提供测试专用投影，Kubernetes 目标指向 loopback。测试沿用既有真实库 fixture 的 1 秒 Outbox 状态机执行预算，以覆盖 JVM 冷启动。缺失投影和发行方不符的两次启动都按约定拒绝。
- 启用完整装配后，现有 poller 在运行，入口 handler 归属正确通道。真实 Outbox wakeup 经过固定 owner 解析和本地主库重读，状态达到 `SUCCEEDED`。这条测试消息对应空 fixture 的缺失 head，业务任务未发生状态推进。编排器的外部调用验证由独立编排测试承担。
- 对 `38b4103` 加入六条候选路径进行干净构建，39 项通过，零失败、零错误、零跳过。25 项覆盖 worker 和 Admin，14 项覆盖编排和消息处理。编排测试断言 owner 调用发生在 SQL 事务外，PREPARED 提示入队发生在本地写事务内。
- T08 验证使用的 Admin dispatcher 与候选的 SHA-256 相同，为 `0110d0400219f7feddc7dfdf89ff57e4a0b285872fced4a38dcd114f49c30a05`。临时 checkout 与 PostgreSQL 数据仅用于本地验证。

#### Manual Checks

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

#### Literal Rules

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


### 当前文档纠正的精确范围

- `docs/egon/plan/2026-12-02-tenant-ingress-phase3-persistence.md`
- `docs/egon/plan/2026-12-02-tenant-ingress-phase3-worker.md`
- `docs/egon/plan/2026-12-02-04-00-tenant-ingress-phase3-persistence.md`
- `docs/egon/plan/2026-12-02-04-00-tenant-ingress-phase3-worker.md`
