# Phase 3 租户入口 feed 纠正计划

| Field | Value |
| --- | --- |
| Document | 2026-12-02-03-41-tenant-ingress-phase3-feed-corrections.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 03:41 PST |
| Updated | 2026-12-02 03:48 PST |
| Owner | Tianshu Admin |
| Repository | tianshu-service |
| Scope | 配置控制租户与 feed 保留修订容量 |
| Source Requirement | Phase 3 最终审计及契约 §4.2 |
| Baseline Revision | 6a6eaa429ac9c0c1c9fa3d4d6cceeaeb97ee2571 |
| Implements Spec | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9，纠正时工作区契约 blob dee6fb6eb0c01c91eef7287e87a8768a8cd2cea9 |
| Effective Specs | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [管理持久化](2026-12-02-tenant-ingress-phase3-persistence.md), [T08](2026-12-02-02-58-tenant-ingress-phase3-t08-persistence.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | None |

## 1. Summary

统一发布、交付和 feed 的控制租户绑定，并用全部保留快照保证 feed 完整并集在 1000 条内。

## 2. Target Spec and Effective Design

### 2.1 Primary target

[租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) §4.2 控制身份、主库同步与栅栏。

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | 已批准的 Phase 3 纠正 | §4.2 | 同一控制租户及完整 feed 容量。 |

### 2.3 Superseded or excluded content

§4.2 的保留快照计数取代旧实施计划中的活动快照计数。Phase 4 的 ACK、排空与退休负责后续释放容量。

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §4.2 控制身份 | 同一现有配置键供发布、交付、feed 的鉴权、启动校验与 PRIMARY 路由使用。 | 合法备用 owner 通过，相同 caller 的默认 owner token 被拒。实际主库只返回配置 owner 数据。 | 现有属性 record、拓扑 guard 和 lease service。 |
| PLAN-REQ-002 | §4.2 完整并集 | 接受前按保留行加本次启用条目核对 1000 上限。封装前使用同一保留容量。 | 旧 fence 保留 1000 条时新修订接受和封装均冲突。精确重放与停用可以通过。 | 命名计数 Mapper、管理仓库和发布服务。 |

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

在隔离基线证明鉴权与容量缺失。先绑定共同控制租户，然后修改命名 SQL、仓库和发布接受边界。最后从干净隔离 checkout 验证当前候选。

### 4.2 Test-first strategy

RED 对真实 Spring 安全链和 PRIMARY fixture 断言备用租户与满容量行为。编译和数据库初始化成功后必须达到四条目标断言。

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | 持久化、编排、worker 和 T08 已提交。 | 独立仓库验证。 | 其他代理对 §5 的源文件和共享 Maven target 修改。 | 使用独立 checkout。 |

### 4.4 Commit boundaries

一个本地纠正提交，十三条精确文件路径。

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| 控制租户一致性 | Required §4.2 | 写端已有同前缀 Long，读端三个静态值。 | 当前属性和 registry 直接承接。 | 一个配置字段，三个既有调用点。 | 复用。 |
| 保留容量 | Required §4.2 | 旧活动计数不覆盖已知撤销修订。 | 计数包含对应范围内所有未删除快照。 | 现有两表 join，原 config 行锁。 | 修改现有命名查询。 |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| 控制租户 | PLAN-REQ-001 | HTTP 默认 token 被误接纳，备用 PRIMARY 数据缺失。 | Spring 属性绑定、现有 registry 和 PRIMARY。 | 共同控制身份。 | Feed 安全与租约路由。 | Step 1 |
| 保留容量 | PLAN-REQ-002 | 旧快照满额情况下仍接受并封装新修订。 | 现有受管 SQL、named Mapper 与 config 行锁。 | 计数、无写入冲突和兼容重放。 | 发布事务和 worker 封装。 | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| 分层与依赖 | §5 的 Service、Repository、DAO 和 XML。 | §4.2 单一 PRIMARY。 | 复用 Egon 事务、Mapper 和 TransactionalOutbox。 | Step 1, MC-ARCH-001 |
| 模型和配置 | 现有读端与写端属性 record。 | §4.2 共同控制租户。 | 相同属性键和默认值，保留两参构造。 | Step 1, MC-MODEL-001, MC-CONFIG-001 |
| 主库和日志 | 发布与 feed 的 LOCAL 事务和 Slf4j。 | §4.2 上限与租约失败语义。 | 既有失败和审计路径。 | Step 1, MC-LOG-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| 类型配置与身份映射 | Spring Boot Binder、DdcTenantRegistry | 现有写端属性和 Phase 2 配置。 | 能覆盖同一属性。 | Reuse | None | Step 1, MC-CONFIG-001 |
| 保留容量和锁 | PostgreSQL count、已有命名 Mapper 与 config 锁 | 当前容量 SQL 和 sealing/acceptance 锁。 | 移除活动过滤即支持。 | Reuse | None | Step 1, MC-REUSE-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §4.2 | Mapper/Repository 带 Retained 语义命名。 | §7 精确文件顺序 | Mapper/Repository 带 Retained 语义命名。 | MC-NAME-001 | Step 1 | PASS |
| Rule 2 | §4.2 | 对绑定控制身份执行正数校验，保留完整 SERVICE 验证。 | §7 精确文件顺序 | 对绑定控制身份执行正数校验，保留完整 SERVICE 验证。 | MC-VALID-001 | Step 1 | PASS |
| Rule 3 | §4.2 | 持续使用配置 record 和既有持久化表示。 | §7 精确文件顺序 | 持续使用配置 record 和既有持久化表示。 | MC-MODEL-001 | Step 1 | PASS |
| Rule 4 | §4.2 | 复用已命名的 guard、registry、属性和事务 Bean。 | §7 精确文件顺序 | 复用已命名的 guard、registry、属性和事务 Bean。 | MC-BEAN-001 | Step 1 | PASS |
| Rule 5 | §4.2 | 复用 Long、Spring Binder 和既有 Egon 组件。 | §7 精确文件顺序 | 复用 Long、Spring Binder 和既有 Egon 组件。 | MC-UTIL-001 | Step 1 | PASS |
| Rule 6 | §4.2 | 沿用 Jackson 与材料 codec，发布存储和传输使用显式固定码。 | §7 精确文件顺序和 Rule 6 补充执行记录 | 固定码保持与现有发布数据字节相同。 | MC-JSON-001 | Step 1 和 Rule 6 补充 | PASS |
| Rule 7 | §4.2 | 使用原控制租户键和默认值，两个 record 一致。 | §7 精确文件顺序 | 使用原控制租户键和默认值，两个 record 一致。 | MC-CONFIG-001 | Step 1 | PASS |
| Rule 9 | §4.2 | 保持 config head 锁、既有 Outbox 和精确进程内重放。 | §7 精确文件顺序 | 保持 config head 锁、既有 Outbox 和精确进程内重放。 | MC-PATTERN-001 | Step 1 | PASS |
| Rule 10 | §4.2 | 继续既有 UTC clock 和租约时间语义。 | §7 精确文件顺序 | 继续既有 UTC clock 和租约时间语义。 | MC-TIME-001 | Step 1 | PASS |
| Rule 11 | §4.2 | 保留现有 Service、Repository 和 named Mapper 责任。 | §7 精确文件顺序 | 保留现有 Service、Repository 和 named Mapper 责任。 | MC-ARCH-001 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Not applicable

Reason: 配置标识与快照数量变更均不改动时间字段、边界、显示或 UTC clock。

## 5. Change File Tree

- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressHttpTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProperties.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressConfiguration.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`
- CREATE `docs/egon/plan/2026-12-02-03-41-tenant-ingress-phase3-feed-corrections.md`

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

RED 使用 6a6eaa4 与精确测试改动。GREEN 使用隔离候选，保留共享 reactor 和开发者改动。

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| Toolchain | Maven 3.9.14 和 Java 25 | 本地缓存可编译。 | 隔离 checkout。 |
| PRIMARY | PostgreSQL 18.3 loopback、UTF8 | 新鲜 fixture，启用已有物理库测试开关。 | 当前受管 SQL、主库和真实 Outbox。 |

### 6.3 Immutable constraints and approved decisions

保留 1000 容量、现有配置键和默认值、现有权限与 token 校验、命名 XML 和物理 PRIMARY。已有远端输入验证保持写事务外。容量冲突前不写意向、fence、配置、任务、审计或 Outbox。恰好 1000 条时仍允许只有停用条目，也允许不可变同修订的精确重放。

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | 启动拓扑 guard 同样使用配置 owner。 | DdcTenantIngressConfiguration.topologyGuard 当前另读默认值。 | 与既有实际 registry 一致。 | 仅配置备用租户时启动失败。 |
| PLAN-CLAR-002 | PostgreSQL count 保持 long。 | 原 XML 是有 tenant 及环境作用域的 count。 | 上限和错误码相同。 | 现有物理计数变化无法确认。 |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — 纠正 feed 权威租户与保留快照容量

- Requirements: PLAN-REQ-001, PLAN-REQ-002
- Dependencies: 6a6eaa4 已交付的 PRIMARY 与工作流 fixture
- Baseline state: Feed 旧默认 owner 和活动快照计数
- Observable outcome: 备用 owner 可进入正确数据租户，达到容量时新修订接受或封装被拒
- End state: 现有调用链、保留容量及重放边界通过独立 PostgreSQL 测试
- Test-first gate: Required — 异常 owner 鉴权及旧保留快照漏计
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressHttpTest.java`

- Purpose: 以同一配置键绑定两个配置 record，构造两种 owner 归属的 SERVICE token。
- Symbols: feedAuthenticatesOnlyTheRegisteredServiceBeforeReadingOrResolvingTheBody
- Repository evidence: 现有 MockMvc 启动真实鉴权链，但属性来自手工构造。
- Dependencies and consumers: Spring 属性绑定、SERVICE token verifier、现有 feed 安全链。
- Why now: 先定义实际缺失行为。
- Contract/signature changes: 相同 caller 下，指定备用 owner 允许、默认 owner 返回 403。
- Input/output and state mapping: 相同 caller 下，指定备用 owner 允许、默认 owner 返回 403。
- Error and edge behavior: 保留对 issuer、resource、客户端及审计失败的检查。
- Standards impact: MC-VALID-001、MC-CONFIG-001、MC-TEST-001。
- Literal rule enforcement: Rule 2 和 Rule 7 由真实绑定与鉴权证明。
- Required change: 以同一配置键绑定两个配置 record，构造两种 owner 归属的 SERVICE token。
- Verification contribution: DdcTenantIngressHttpTest 在旧鉴权链误放行默认 owner，修复后备用 owner 成功。
- After this file: DdcTenantIngressHttpTest 在旧鉴权链误放行默认 owner，修复后备用 owner 成功。

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`

- Purpose: 保留默认读测试，再通过真实配置映射证明备用控制租户的读隔离。
- Symbols: usesManagedDdlAndAValidatedPrimaryBatchWithoutCrossingTenantOrEnvironment
- Repository evidence: 现有真实 PRIMARY fixture 有两个数据租户和另一个环境。
- Dependencies and consumers: 实际 Registry、命名 Mapper、只读事务和 Binder。
- Why now: 先定义实际缺失行为。
- Contract/signature changes: 默认值映射到 101 的撤销数据，备用 owner 映射到 102 的当前修订。
- Input/output and state mapping: 默认值映射到 101 的撤销数据，备用 owner 映射到 102 的当前修订。
- Error and edge behavior: 另一 owner 的已知修订在备用 owner feed 下返回 SCOPE_DENIED。
- Standards impact: MC-REUSE-001、MC-CONFIG-001、MC-TEST-001。
- Literal rule enforcement: Rule 7 和 Rule 11 由配置到实际 PRIMARY 的路由证明。
- Required change: 保留默认读测试，再通过真实配置映射证明备用控制租户的读隔离。
- Verification contribution: DdcTenantIngressPersistenceTest 的备用 owner 读取在旧实现拿不到修订。
- After this file: DdcTenantIngressPersistenceTest 的备用 owner 读取在旧实现拿不到修订。

#### File 3 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`

- Purpose: 种入旧 fence 的 REVOKED 行，验证容量边界与新封装冲突。
- Symbols: verifyProgressAndFences、verifyNextHeadAndCapacity
- Repository evidence: 现有 fixture 的容量历史只包含当前 fence 的 PREPARED 快照。
- Dependencies and consumers: 受管 SQL、真实 PRIMARY、行锁、快照守卫和管理仓库。
- Why now: 先定义实际缺失行为。
- Contract/signature changes: 1 个当前快照加 999 个旧快照，当前精确重放成功，推进 fence 后，新修订封装被拒。
- Input/output and state mapping: 1 个当前快照加 999 个旧快照，当前精确重放成功，推进 fence 后，新修订封装被拒。
- Error and edge behavior: 保持不可变快照、旧 head 拒绝和权限等既有断言。
- Standards impact: MC-ARCH-001、MC-PATTERN-001、MC-TEST-001。
- Literal rule enforcement: Rule 11 由现有 Mapper 路径、事务和实际 PostgreSQL 证明。
- Required change: 种入旧 fence 的 REVOKED 行，验证容量边界与新封装冲突。
- Verification contribution: 旧实现错误成功封装，GREEN 以现有容量码拒绝。
- After this file: 旧实现错误成功封装，GREEN 以现有容量码拒绝。

#### File 4 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`

- Purpose: 使用同一父 fixture 验证旧保留容量限制发布和成功重放。
- Symbols: retainedRevocationsReserveFeedCapacityAcrossPublicationAndReplay
- Repository evidence: 现有 T08 fixture 由真实发布、Outbox 和交付封装快照。
- Dependencies and consumers: 发布服务、工作流 fixture、快照和事务 Outbox。
- Why now: 先定义实际缺失行为。
- Contract/signature changes: 满额重放、满额停用、停用后重新启用时 409，核对整个持久路径前后。
- Input/output and state mapping: 满额重放、满额停用、停用后重新启用时 409，核对整个持久路径前后。
- Error and edge behavior: 满额的拒绝后无本地写入或远端资源变更。
- Standards impact: MC-PATTERN-001、MC-LOG-001、MC-TEST-001。
- Literal rule enforcement: Rule 9 和 Rule 11 由既有发布事务及 Outbox 行集核对。
- Required change: 使用同一父 fixture 验证旧保留容量限制发布和成功重放。
- Verification contribution: 旧实现没有抛出容量错误，GREEN 断言 409 及调用与状态。
- After this file: 旧实现没有抛出容量错误，GREEN 断言 409 及调用与状态。

#### File 5 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProperties.java`

- Purpose: 为规范构造器添加显式绑定，使用配置 owner 完成既有 token 条件。
- Symbols: DdcTenantIngressProperties、authorizedCaller
- Repository evidence: 当前 record 默认 owner 常量参与 SERVICE tenant 校验，写端已绑定同前缀。
- Dependencies and consumers: 写端 DdcTenantIngressControlProperties 的语义、现有 feed SecurityConfiguration 和两参构造调用。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 同配置键绑定正数 Long，通过精确十进制字符串匹配 principal。
- Input/output and state mapping: 同配置键绑定正数 Long，通过精确十进制字符串匹配 principal。
- Error and edge behavior: 保留缺省值和两参构造。非法绑定值由 Jakarta Validation 拒绝。
- Standards impact: MC-VALID-001、MC-MODEL-001、MC-CONFIG-001。
- Literal rule enforcement: Rule 2、Rule 3、Rule 7 由不可变 record、正数校验和同键绑定落实。
- Required change: 为规范构造器添加显式绑定，使用配置 owner 完成既有 token 条件。
- Verification contribution: 真实 HTTP 和 PRIMARY fixture 均从该 record 使用绑定值。
- After this file: 真实 HTTP 和 PRIMARY fixture 均从该 record 使用绑定值。

#### File 6 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressConfiguration.java`

- Purpose: 在旧 Bean factory 注入 feed 属性并按绑定值校验 startup。
- Symbols: topologyGuard
- Repository evidence: 已有启用态 guard 校验路线后要求默认控制身份。
- Dependencies and consumers: 现有 registry、拓扑 guard 和同配置注册的属性。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 使用配置 owner 查询实际 tenant binding。
- Input/output and state mapping: 使用配置 owner 查询实际 tenant binding。
- Error and edge behavior: 缺少映射仍启动失败。
- Standards impact: MC-BEAN-001、MC-CONFIG-001。
- Literal rule enforcement: Rule 4 和 Rule 7 保留原 bean 名并复用类型明确的配置。
- Required change: 在旧 Bean factory 注入 feed 属性并按绑定值校验 startup。
- Verification contribution: 编译覆盖工厂签名，实际 Mapping 由 PRIMARY fixture 证实。
- After this file: 编译覆盖工厂签名，实际 Mapping 由 PRIMARY fixture 证实。

#### File 7 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseService.java`

- Purpose: 按配置控制身份进入已有上下文和只读事务。
- Symbols: authorityBatch
- Repository evidence: 已有短 PRIMARY 只读事务和 registry 映射。
- Dependencies and consumers: 既有 snapshot repository、DdcTenantContextExecutor 和属性。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 配置控制身份映射成内部数据租户，沿用环境和项目 allowlist。
- Input/output and state mapping: 配置控制身份映射成内部数据租户，沿用环境和项目 allowlist。
- Error and edge behavior: 无映射或读失败仍为不可用，其他租户的 known 不可取。
- Standards impact: MC-ARCH-001、MC-CONFIG-001、MC-REUSE-001。
- Literal rule enforcement: Rule 7 和 Rule 11 保留真实映射和既有 read-only PRIMARY。
- Required change: 按配置控制身份进入已有上下文和只读事务。
- Verification contribution: 真实 PRIMARY fixture 返回备用 owner 的当前修订。
- After this file: 真实 PRIMARY fixture 返回备用 owner 的当前修订。

#### File 8 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`

- Purpose: 重命名计数查询并用 long 对齐 PostgreSQL count。
- Symbols: countRetainedSnapshots
- Repository evidence: 现有内部 Mapper 方法返回当前活动快照 int。
- Dependencies and consumers: 对应 XML 的 named statement 与管理仓库。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 数据租户与环境输入映射成数据库 long 计数。
- Input/output and state mapping: 数据租户与环境输入映射成数据库 long 计数。
- Error and edge behavior: 没有保留行时返回零。
- Standards impact: MC-NAME-001、MC-ARCH-001。
- Literal rule enforcement: Rule 1 和 Rule 11 对齐语义命名与 Egon Mapper 边界。
- Required change: 重命名计数查询并用 long 对齐 PostgreSQL count。
- Verification contribution: 受管 PRIMARY fixture 通过实际映射读取容量。
- After this file: 受管 PRIMARY fixture 通过实际映射读取容量。

#### File 9 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`

- Purpose: 移除仅计当前可用快照的过滤并从 PostgreSQL 返回 long。
- Symbols: countRetainedSnapshots
- Repository evidence: 当前 SQL 连接绑定与快照，额外过滤 revoked、fence 与 state。
- Dependencies and consumers: Egon 现有分片路线和同名 Mapper。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 保留同 tenant、环境和两表未删除约束，返回全部保留修订数。
- Input/output and state mapping: 保留同 tenant、环境和两表未删除约束，返回全部保留修订数。
- Error and edge behavior: 旧 fence 或已撤销不释放容量，其他租户和环境不占本配额。
- Standards impact: MC-ARCH-001、MC-PATTERN-001。
- Literal rule enforcement: Rule 11 继续使用既有物理表和命名 XML。
- Required change: 移除仅计当前可用快照的过滤并从 PostgreSQL 返回 long。
- Verification contribution: 真实管理受管 DDL fixture 验证含旧状态的计数和封装拒绝。
- After this file: 真实管理受管 DDL fixture 验证含旧状态的计数和封装拒绝。

#### File 10 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`

- Purpose: 将 API 命名与完整保留容量一致。
- Symbols: retainedSnapshotCount、MAX_RETAINED_SNAPSHOTS
- Repository evidence: 现有内部仓库开放活动快照计数与 1000 上限。
- Dependencies and consumers: 发布接受服务和管理仓库实现。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 固定 owner data tenant 下的环境计数为 long。
- Input/output and state mapping: 固定 owner data tenant 下的环境计数为 long。
- Error and edge behavior: 保留现有容量失败码。
- Standards impact: MC-NAME-001、MC-ARCH-001。
- Literal rule enforcement: Rule 1 和 Rule 11 使用仓库语义命名及既有签名层。
- Required change: 将 API 命名与完整保留容量一致。
- Verification contribution: 真实发布及封装路径使用同一计数与上限。
- After this file: 真实发布及封装路径使用同一计数与上限。

#### File 11 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`

- Purpose: 同一事务下转调保留计数，并保持原重放顺序。
- Symbols: retainedSnapshotCount、sealSnapshot
- Repository evidence: 封装锁 accepted head 和 intent，并在容量判断之前匹配已有不可变修订。
- Dependencies and consumers: 既有 named Mapper、事务和同修订重放。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 已有匹配直接返回。新增前计入全部保留行。
- Input/output and state mapping: 已有匹配直接返回。新增前计入全部保留行。
- Error and edge behavior: 达到上限时拒绝新增，旧 head 或 fence 拒绝逻辑照常。
- Standards impact: MC-ARCH-001、MC-PATTERN-001。
- Literal rule enforcement: Rule 9 与 Rule 11 保留配置行锁和 named Mapper。
- Required change: 同一事务下转调保留计数，并保持原重放顺序。
- Verification contribution: 实际物理库验证精确重放可通过且新修订被拒绝。
- After this file: 实际物理库验证精确重放可通过且新修订被拒绝。

#### File 12 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`

- Purpose: 将保留容量判断置于已锁定的历史验证之后、意向写入之前。
- Symbols: accept
- Repository evidence: 现有服务先写意向和 fence，再计算当前活动快照。
- Dependencies and consumers: 现有 config 行锁、管理仓库及事务 Outbox。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 保留数加本次启用数超过 1000 则在写意向前返回既有 409。
- Input/output and state mapping: 保留数加本次启用数超过 1000 则在写意向前返回既有 409。
- Error and edge behavior: 幂等重放先返回。恰好 1000 时可接受零启用条目。
- Standards impact: MC-PATTERN-001、MC-LOG-001、MC-ARCH-001。
- Literal rule enforcement: Rule 9 和 Rule 11 维持现有边界与原子事务。
- Required change: 将保留容量判断置于已锁定的历史验证之后、意向写入之前。
- Verification contribution: T08 的满额拒绝无持久变更且成功重放无重复。
- After this file: T08 的满额拒绝无持久变更且成功重放无重复。

#### File 13 — `CREATE docs/egon/plan/2026-12-02-03-41-tenant-ingress-phase3-feed-corrections.md`

- Purpose: 记录两项修正、RED/GREEN 实测结果及 17/10 复核。
- Symbols: 本执行计划
- Repository evidence: 原契约 §4.2 与已提交管理、发布及工作流计划。
- Dependencies and consumers: 本纠正 Step、Plan 结构校验器与真实 PRIMARY 证据。
- Why now: 沿用前面的验证契约和现有依赖链。
- Contract/signature changes: 精确文件清单、执行顺序和边界。
- Input/output and state mapping: 精确文件清单、执行顺序和边界。
- Error and edge behavior: 明确 ACK、排空和受管退休前不能释放历史容量。
- Standards impact: MC-SCOPE-001、MC-BLOCKER-001。
- Literal rule enforcement: Rule 11 跟踪现有分层和事务证据。
- Required change: 记录两项修正、RED/GREEN 实测结果及 17/10 复核。
- Verification contribution: 严格 Plan 校验与提交范围复核。
- After this file: 严格 Plan 校验与提交范围复核。

- Verification command: `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -DreuseForks=false -Dtest=DdcTenantIngressHttpTest,DdcTenantIngressLeaseServiceTest,DdcTenantIngressConnectorTest,DdcTenantIngressPersistenceTest,DdcTenantIngressManagementPersistenceTest,DdcTenantIngressWorkflowPersistenceIT,DdcTenantIngressPublicationServiceTest,DdcTenantIngressWorkerApplicationTest clean test`
- Validation working directory: /Users/mario/SelfProject/Stellar-Enclosure/tianshu-service 的独立临时 checkout
- Expected result: 四个基线行为 RED，候选聚焦物理测试通过，无跳过或错误。
- Failure returns to: §8 对应文件，确认命名 Mapper 及 fixture 启用状态。
- Completion criteria: 两个验收要求、真实 PRIMARY、严格计划校验及路径级检查全部通过。
- Rollback: 可对本提交单独回退。回退会恢复旧控制租户与旧容量行为，应保持修复或前向修正。
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressHttpTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProperties.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressConfiguration.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`, `docs/egon/plan/2026-12-02-03-41-tenant-ingress-phase3-feed-corrections.md`
- Commit: `fix(tianshu): align tenant ingress lease authority and capacity`

## 8. Test, Validation, and Quality Gates

| Gate/order | Working directory | Command or method | Scope | Expected result | Failure returns to | Requirements/runtime boundary |
| --- | --- | --- | --- | --- | --- | --- |
| RED | 独立 6a6eaa4 checkout | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressHttpTest,DdcTenantIngressPersistenceTest,DdcTenantIngressManagementPersistenceTest,DdcTenantIngressWorkflowPersistenceIT#retainedRevocationsReserveFeedCapacityAcrossPublicationAndReplay clean test` | HTTP、PRIMARY、封装和实际发布。 | 4 个目标断言失败。 | Files 1–4 | PLAN-REQ-001、PLAN-REQ-002 |
| GREEN | 独立候选 checkout | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -DreuseForks=false -Dtest=DdcTenantIngressHttpTest,DdcTenantIngressLeaseServiceTest,DdcTenantIngressConnectorTest,DdcTenantIngressPersistenceTest,DdcTenantIngressManagementPersistenceTest,DdcTenantIngressWorkflowPersistenceIT,DdcTenantIngressPublicationServiceTest,DdcTenantIngressWorkerApplicationTest clean test` | 同模块及现有 worker 上下文和 T08。 | 通过且零跳过。 | Files 5–12 | PLAN-REQ-001、PLAN-REQ-002 |
| Static | Tianshu repo | `git diff --check`，严格 Plan 校验和精确路径。 | 仓库与验收证据。 | 无格式或范围错误。 | File 13 | 计划与交付范围。 |

## 9. Migration, Compatibility, Rollout, and Rollback

本纠正没有新 DDL 或迁移。SQL 使用已受管快照表和绑定表的同 tenant、环境与未删除条件。现有事务的 config 行锁仍串行化接受和封装。计入全部保留修订覆盖可续租项与已知撤销项并集。旧 fence、已撤销行和尚未被请求的保留项仍占容量。Phase 4 必须在 ACK、排空和受管退休后释放占用。本 Step 保留数据及默认配置，物理验证限定 loopback PRIMARY。

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §4.2 控制身份 | Step 1 | 1, 2, 5, 6, 7 | RED、GREEN | 真实鉴权及备选 owner 主库隔离。 |
| PLAN-REQ-002 | §4.2 容量上限 | Step 1 | 3, 4, 8, 9, 10, 11, 12 | RED、GREEN | 满额重放与停用、前置拒绝与无写入。 |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | 保守计数在停用后仍占预算。 | Step 1 | §4.2 全量并集限制。 | Phase 4 历史退休 | 等待 ACK 和排空机制释放容量。 |
| RISK-002 | 实际容量路径与路由需要真实主库。 | Step 1 | 现有受管迁移及 PRIMARY fixtures。 | Step 1 | 本地隔离运行，不连接部署环境。 |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

两项纠正分别可由配置身份和容量行为观察。

### 12.2 Spec consistency

完整并集、单次 feed、固定 owner 和既有 fence 继续遵循契约。

### 12.3 Repository executability

使用既有 Maven reactor、缓存依赖和 PostgreSQL fixtures。候选与基础提交隔离。

### 12.4 Test and release completeness

实际成功、权限拒绝、旧快照满额、无业务写入和重放均可核对。

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Admin 的 controller、配置、Service、Repository、Egon named Mapper。 | 同一已验证分层。 | §8 实际执行及提交前复核。 |
| MC-REUSE-001 | Applicable | PASS | DdcTenantRegistry、已有 Spring 绑定、配置行锁和 PRIMARY。 | 现有能力覆盖配置、路由及计数。 | §8 实际执行及提交前复核。 |
| MC-DEP-001 | Applicable | PASS | §5 无 POM、starter 或 DDL。 | 沿用 Maven 缓存和现有 PostgreSQL fixture。 | §8 实际执行及提交前复核。 |
| MC-NAME-001 | Applicable | PASS | §7 Mapper/Repository 计数符号。 | 命名匹配所有保留修订的语义。 | §8 实际执行及提交前复核。 |
| MC-VALID-001 | Applicable | PASS | 规则为固定配置的正数、原 SERVICE token 所有校验。 | 实际 HTTP 安全链可证同 caller 的合法及拒绝路径。 | §8 实际执行及提交前复核。 |
| MC-MODEL-001 | Applicable | PASS | 保留 DdcTenantIngressProperties record 与两参兼容构造。 | 无新 PO/DTO 或材料形状。 | §8 实际执行及提交前复核。 |
| MC-CONVERT-001 | Not applicable | N/A | Mapper 返回单一 count，不引入 PO/BO 对象变换。 | 原 Egon converters 和材料映射仍由既有模块承担。 | §8 实际执行及提交前复核。 |
| MC-LOG-001 | Applicable | PASS | 保留 feed 和发布现有错误与审计路径。 | 新增判断无机密或用户材料输出。 | §8 实际执行及提交前复核。 |
| MC-BEAN-001 | Applicable | PASS | 既有命名拓扑 guard、现有属性 Bean 和限定的 Registry。 | 真实 Spring 安全测试和隔离启动验证注入。 | §8 实际执行及提交前复核。 |
| MC-UTIL-001 | Applicable | PASS | Long、Spring Boot Binder、现有 JDBC 和事务 API。 | 无需自写类型绑定或引入依赖。 | §8 实际执行及提交前复核。 |
| MC-JSON-001 | Applicable | PASS | 发布保留原 Jackson codec 和业务材料，以显式固定码写任务与变更历史。 | 保持已有状态、发布方式和变更类型的持久值。 | §8 和 Rule 6 补充的验证门槛。 |
| MC-TIME-001 | Not applicable | N/A | 两项修正仅涉及租户标识和修订数量。 | 不改变 Clock、时间字段和租约预算。 | §8 实际执行及提交前复核。 |
| MC-CONFIG-001 | Applicable | PASS | 两个 record 使用相同前缀、键和默认值。 | 替换 owner 的 HTTP 和主库用例覆盖绑定与读隔离。 | §8 实际执行及提交前复核。 |
| MC-PATTERN-001 | Applicable | PASS | 原 config head 串行化、仓库 guard 和事务 Outbox。 | 移动容量判断与复用事务，无单独状态机。 | §8 实际执行及提交前复核。 |
| MC-SCOPE-001 | Applicable | PASS | §5 及 §7 的十三个精确文件。 | 作用于 Tianshu 后端，不涉及其他模块或工作区文件。 | §8 实际执行及提交前复核。 |
| MC-TEST-001 | Applicable | PASS | §8 有 HTTP、Mapper、Workflow 和干净构建的实测门槛。 | 可复现两个基线缺失，需通过所有候选回归。 | §8 实际执行及提交前复核。 |
| MC-BLOCKER-001 | Applicable | PASS | 父代理已批准范围，实际依赖是现有的本地主库和缓存。 | 实现之前无未决设计，提交仍需满足 §8。 | §8 实际执行及提交前复核。 |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

保留既有发布 CQE、HTTP feed 和 SERVICE 鉴权契约。匹配 owner 的输入来自受管属性，通过现有 registry 得到数据租户。

## Backend generation and dependency evidence

复用现有依赖、命名 Mapper、已受管表和主库事务。本 Step 的结构、配置和容量调整均无生成器调用。

## 执行证据

- RED 在 6a6eaa4 的独立 checkout 执行 5 项，得到 4 个目标断言失败、零错误、零跳过。实际 HTTP 接受了默认 owner 到 body 校验才返回 400，备用 owner 的 PRIMARY 结果为空。达到上限时，旧计数仍允许发布和封装新修订。
- 候选基线是 42234f4。该基线相较 RED 只提交了已批准的依赖文档。Java/Maven 使用干净 reactor，PostgreSQL 18.3 使用 UTF8 的一次性本地 PRIMARY。Worker 启动用例和 T08 分别需要不同的进程全局 Snowflake machine ID，因此 GREEN 让各测试类使用独立 JVM。
- 管理仓库用例的 PostgreSQL 实际状态为保留 1000 条、活动 0 条。对这一 fixture 的物理计数查询运行 `EXPLAIN (ANALYZE, BUFFERS)`，现有两个索引支持关联与计数。此测量只描述本地 fixture，未测部署数据、锁等待或复制延迟。
- GREEN 在 42234f4 加入十二条源代码与测试路径后干净构建。33 项通过，零失败、零错误、零跳过。真实库用例包括备用 owner、满额封装、8 项 T08 工作流及启用态 Publisher。相同 revision 重放与满额停用成功，已撤销的保留修订阻止重新启用，持久行和远端资源调用无副作用。
- §12.5 的 17 项 Manual Check 与 §4.8 的 10 项 Literal Rule 均对最终候选复核。精确比对隔离候选的 12 条源码/测试路径，确认提交内容与已验证字节一致。严格 Plan 校验与 Git 空白校验通过。

## Rule 6 补充执行记录

父代理在 76fb39a 的最终源码审计中确认，新增入口发布服务的存储状态、发布方式和变更类型仍依赖旧枚举的 Java 名称。仅修改 `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java` 和本计划。将新入口边界改为显式稳定值 `PUBLISHING`、`FAILED`、`SUPERSEDED`、`UPDATE`、`ASYNC`，与基线存储值逐项相等。普通配置端及旧枚举由已有实现维护。

使用同一隔离 PostgreSQL 检查原请求接受和重放、实际持久化的新 revision，以及已失败任务转下一 attempt。Maven 运行 `DdcTenantIngressPublicationServiceTest` 和 `DdcTenantIngressWorkflowPersistenceIT` 的满额重放与失败重试用例。此项改变固定码的来源，原有持久状态与传输值保持逐字节一致。严格 Plan 复核后独立提交 `fix(tianshu): pin tenant ingress publication codes`。

补充候选在本地 PostgreSQL 18.3 通过 15 项聚焦测试，零失败、零错误、零跳过。其中 13 项为发布服务回归，2 项为实际工作流。逐项比较旧枚举名称与固定值，确认只有这五处替换和三个未使用导入移除。
