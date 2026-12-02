# 天枢入口开通命令按 Unicode 码点限制名称

| Field | Value |
| --- | --- |
| Document | 2026-12-02-03-55-tenant-ingress-unicode-command.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 03:55 PST |
| Updated | 2026-12-02 03:55 PST |
| Owner | 天枢 Admin |
| Repository | tianshu-service |
| Scope | DdcTenantIngressProvisionCommandBO 及实际 YAML 到 owner command 工厂验证 |
| Source Requirement | 父任务授权 Phase 3 接入名称校验证据与独立纠正计划 |
| Baseline Revision | bd9901bf12b25c7be811a21c330ff8bd0bfb465c |
| Implements Spec | [租户入口技术契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | Phase 0 v1 + Phase 3 §5.1 + 冻结 tenant-ingress.schema.json |
| Effective Specs | [契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md), [Schema](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/tenant-ingress.schema.json) |
| Depends On Plans | [原功能](2026-12-02-02-20-tenant-ingress-phase3-intake.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | None |

## 1. Summary

Schema 冻结的 name.maxLength=128 计 Unicode 码点。以 UTF-16 代码单元判长会在依赖边界拒绝合法名称。把名称的 200 长度上限从 UTF-16 单元改为 Java String.codePointCount(0, length)。保留现有非空、去首尾空白检查、字符校验、应用集合、ID、回执字段与摘要。 单步提交，运行隔离测试及已有重点回归。

## 2. Target Spec and Effective Design

### 2.1 Primary target

[技术契约 §5、§5.1、§7 T08](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) 与其冻结的 [Draft-07 Schema](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/tenant-ingress.schema.json)。保留规范化 JSON、名称、create/adopt 和事务。父任务允许源码、本机依赖和隔离 PostgreSQL。

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | Approved | §5、§5.1、T08 | 合法入口 YAML 和 owner 开通路径 |
| Dependency | [Schema](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/tenant-ingress.schema.json) | 冻结 | name.maxLength | 128 码点和字符保真 |

### 2.3 Superseded or excluded content

没有 Schema、SQL、POM、传出 JSON、旧管理 HTTP DTO、部署或环境变更。

## 3. Effective Requirements and Acceptance

以下为 Plan-local trace aliases。

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5、Schema name | 128 个合法码点在 owner 开通链保真 | 隔离归档中的真实 Draft-07 Validator、command factory 和 JSON 冻结/原工单重放。确认 128 补充字符通过、Schema 仍拒绝 129、内部 200/201 边界正确。 | 修正已有长度谓词和注解 |
| PLAN-REQ-002 | §5.1、T08 | 保留原内部长度上限、其它规则、角色和幂等 | 200 码点允许，201 拒绝，旧管理 HTTP 限制保持 | 保留接口和数据库形状 |

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

测试优先，之后仅编辑 §5 的生产文件。保持 200 数值上限，统一长度单位为 Unicode 码点。名称未经追加 trim 或归一化。若部署端仍需管理 HTTP 限制，现有 HTTP DTO 负责。

### 4.2 Test-first strategy

在当前可编译隔离源码放入 §7 测试。先证实期望接受行为在原实现失败，再通过修复验证。

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | 当前已提交 HEAD 与现有组件 | 另一 owner repo 的隔离路径 | 同一源文件和共享 Maven target | 依赖边界需要同版本可重放 |

### 4.4 Commit boundaries

各仓库一个精确路径本地提交，交付以 SHA、行为证据和范围审查闭合。

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| 名称检查 | Required §5/Schema | Draft-07 use code points，`String.length()` 和 `@Size` 按 UTF-16 | JDK `codePointCount` 及现有 Hibernate Validator 9.1.5.Final `CodePointLength`，默认 NONE | 仅既有字段，无新依赖/协议/Mapper | Implement |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| 名称单位校正 | PLAN-REQ-001、002 | existing test suite selector | 既有 JDK/Validator 和测试环境 | 同语义允许合法名称 | owner 路径 | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| Architecture profile | Admin 传统分层 | 原边界 | 仅现有字段 | Step 1; MC-ARCH-001 |
| Reuse/capability | JDK 与现有 Hibernate Validator | 无新依赖 | 沿用同 mapper/验证入口 | Step 1; MC-REUSE-001 / MC-DEP-001 |
| Naming/model/validation/conversion | 原 BO、DTO、PO 名称 | 不新增模型或映射 | 修正长度单位，验证组不变 | Step 1; MC-VALID-001 |
| Bean/logging/util/JSON/time/config | 现规则适用 | 无新依赖/Bean/配置 | 不新增日志或 JSON 字段 | Step 1; MC-JSON-001 |
| Business variation/pattern | 单字符串验证 | 直接调用 | 保持原 guard | Step 1; MC-PATTERN-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| 按码点验证 | Components common validation、JDK 与现有 Validator | common 未发现 equivalent 注解。JDK `String.codePointCount`；已安装 Validator jar `org.hibernate.validator.constraints.CodePointLength` | 精确符合且无需归一化 | 复用 | None | Step 1; MC-REUSE-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | DTO、BO、PO 沿真实模块命名，测试沿原类型。 | §8 | Step 1 | PASS |
| Rule 2 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 沿用 owner 的既有 validator 和验证组，修正计量单位，保留非空和空白检查。 | §8 | Step 1 | PASS |
| Rule 3 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 不改变原 BO、PO 或 record 的构造方式，保留既有 MapStruct Converter。 | §8 | Step 1 | PASS |
| Rule 4 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 无新增 Bean、业务日志或注入变更。 | §8 | Step 1 | PASS |
| Rule 5 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | JDK 与类路径现有 Validation Provider，无 POM 补充。 | §8 | Step 1 | PASS |
| Rule 6 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 不新增 JSON 字段/映射，无 JSON 名称归一化，Rule 6 已发布枚举保持。 | §8 | Step 1 | PASS |
| Rule 7 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 无配置或 profile 变化。 | §8 | Step 1 | PASS |
| Rule 9 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 现有字段局部校验，无新增复杂业务分支。 | §8 | Step 1 | PASS |
| Rule 10 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 持续保留现有 java.time 和 UTC 语义。 | §8 | Step 1 | PASS |
| Rule 11 | §5、§5.1 | 现 Admin 名称边界 | §5、§7 | 单一 Admin 传统三层路径保持。 | §8 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Not applicable

Reason: 只改变租户名称长度计量，既有时间戳、时区、精度和时钟不受影响。

## 5. Change File Tree

| Operation | Path | Current evidence/symbol | Final symbols/state | Responsibility | Step | Requirements | Validation owner |
| --- | --- | --- | --- | --- | --- | --- | --- |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactoryTest.java` | DdcTenantIngressProvisionCommandFactoryTest | 新增真实解析到工厂到原工单往返测试。以补充字符测试 Schema 128 上限和内部 200/201 界限。 | 名称单位校正 | Step 1 | PLAN-REQ-001、002 | §8 |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressProvisionCommandBO.java` | DdcTenantIngressProvisionCommandBO | 现有 record 名称判断用 codePointCount，200 上限、空白和控制字符语义与其它字段保持。 | 名称单位校正 | Step 1 | PLAN-REQ-001、002 | §8 |
| CREATE | `docs/egon/plan/2026-12-02-03-55-tenant-ingress-unicode-command.md` | 2026-12-02-03-55-tenant-ingress-unicode-command.md | 记录基线、验证和精确 Step，提交前追加执行证据。 | 名称单位校正 | Step 1 | PLAN-REQ-001、002 | §8 |

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

从 `bd9901bf12b25c7be811a21c330ff8bd0bfb465c` 归档验证。保留其它所有者的工作和阶段已封存内容。

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| Build | `java -version`、`mvn -version` | JVM 25 和现 Maven 缓存，编译只使用隔离归档 target | 本机 |
| Owner PG | 现有 `TenantIngressIdentityProvisionPostgresTest` 使用精确 loopback URL | 每次测试新建空库，仅在守柄路径启用 | 隔离 PG18.3 |

### 6.3 Immutable constraints and approved decisions

冻结 Schema、已应用 SQL、POM、老 HTTP DTO、已有鉴权操作保持。没有 env、发布、镜像或 DB 部署操作。

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | 边界按码点计数并保持内部 200 | Schema 的 Unicode 上限和数据库 VARCHAR(200) | 不改名称文本和长度数值，ASCII/原合法名称保持 | 测试回归前停步 |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — 保证最大合法入口名称到达所有者

- Requirements: `PLAN-REQ-001`, `PLAN-REQ-002`
- Dependencies: None
- Baseline state: Schema 接受 128 个补充字符，后续 UTF-16 guard 拒绝。
- Observable outcome: 隔离归档中的真实 Draft-07 Validator、command factory 和 JSON 冻结/原工单重放。确认 128 补充字符通过、Schema 仍拒绝 129、内部 200/201 边界正确。
- End state: 仅名称计量一致，保留旧 HTTP、所有者协议和数据模型。
- Test-first gate: Required — 真实 owner/cmd 对合法 128 个补充字符拒绝。
- Manual Checks: `MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001`
- Literal Rules: `Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11`
- Ordered files:

#### File 1 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactoryTest.java`

- Purpose: 新增真实解析到工厂到原工单往返测试。以补充字符测试 Schema 128 上限和内部 200/201 界限。
- Symbols: `DdcTenantIngressProvisionCommandFactoryTest`
- Repository evidence: 测试使用当前 schema 配置和原 MaterialCodec、既有 JUnit 及 AssertJ。
- Dependencies and consumers: 测试使用当前 schema 配置和原 MaterialCodec、既有 JUnit 及 AssertJ。
- Why now: 按测试优先与真实调用依赖排列，方案证据最后补齐。
- Contract/signature changes: 保留现有签名和字段。
- Input/output and state mapping: 128 Unicode 码点名称保真，内部上限 200，原摘要与 SQL 均保留。
- Error and edge behavior: 第一次运行 on baseline 预期 Schema 成功后 factory 报 TENANT_INGRESS_OWNER_COMMAND_INVALID，200 码点直入也失败。
- Standards impact: `MC-ARCH-001`, `MC-VALID-001`, `MC-SCOPE-001`, `MC-TEST-001`。依赖、校验组、命名、现有 Bean 和映射维持。
- Literal rule enforcement: `Rule 2` 延续真实入口校验，`Rule 5` 复用已有能力，`Rule 11` 保留现有包。
- Required change: 新增真实解析到工厂到原工单往返测试。以补充字符测试 Schema 128 上限和内部 200/201 界限。
- Verification contribution: §8 重点行为和静态证据。
- After this file: 第一次运行 on baseline 预期 Schema 成功后 factory 报 TENANT_INGRESS_OWNER_COMMAND_INVALID，200 码点直入也失败。

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressProvisionCommandBO.java`

- Purpose: 现有 record 名称判断用 codePointCount，200 上限、空白和控制字符语义与其它字段保持。
- Symbols: `DdcTenantIngressProvisionCommandBO`
- Repository evidence: DdcTenantIngressProvisionCommandFactory.current、canonical、origin，现有 Jackson 边界和跨 owner HTTP 输入。
- Dependencies and consumers: DdcTenantIngressProvisionCommandFactory.current、canonical、origin，现有 Jackson 边界和跨 owner HTTP 输入。
- Why now: 按测试优先与真实调用依赖排列，方案证据最后补齐。
- Contract/signature changes: 保留现有签名和字段。
- Input/output and state mapping: 128 Unicode 码点名称保真，内部上限 200，原摘要与 SQL 均保留。
- Error and edge behavior: 201 码点仍拒绝。不可变原输入、原 name 文本、所有摘要规则不变。
- Standards impact: `MC-ARCH-001`, `MC-VALID-001`, `MC-SCOPE-001`, `MC-TEST-001`。依赖、校验组、命名、现有 Bean 和映射维持。
- Literal rule enforcement: `Rule 2` 延续真实入口校验，`Rule 5` 复用已有能力，`Rule 11` 保留现有包。
- Required change: 现有 record 名称判断用 codePointCount，200 上限、空白和控制字符语义与其它字段保持。
- Verification contribution: §8 重点行为和静态证据。
- After this file: 201 码点仍拒绝。不可变原输入、原 name 文本、所有摘要规则不变。

#### File 3 — `CREATE docs/egon/plan/2026-12-02-03-55-tenant-ingress-unicode-command.md`

- Purpose: 记录基线、验证和精确 Step，提交前追加执行证据。
- Symbols: `2026-12-02-03-55-tenant-ingress-unicode-command.md`
- Repository evidence: 现冻结合同和已运行隔离测试。
- Dependencies and consumers: 现冻结合同和已运行隔离测试。
- Why now: 按测试优先与真实调用依赖排列，方案证据最后补齐。
- Contract/signature changes: 保留现有签名和字段。
- Input/output and state mapping: 128 Unicode 码点名称保真，内部上限 200，原摘要与 SQL 均保留。
- Error and edge behavior: 本文件无运行语义。
- Standards impact: `MC-ARCH-001`, `MC-VALID-001`, `MC-SCOPE-001`, `MC-TEST-001`。依赖、校验组、命名、现有 Bean 和映射维持。
- Literal rule enforcement: `Rule 2` 延续真实入口校验，`Rule 5` 复用已有能力，`Rule 11` 保留现有包。
- Required change: 记录基线、验证和精确 Step，提交前追加执行证据。
- Verification contribution: §8 重点行为和静态证据。
- After this file: 本文件无运行语义。

- Validation working directory: tianshu-service 相同 HEAD 的隔离源码归档。
- Verification command: `mvn -o -B -ntp -Dmaven.repo.local=/Users/mario/maven/repository -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressProvisionCommandFactoryTest,DdcTenantIngressDocumentValidatorTest test`。
- Expected result: 记录实际 RED 和 GREEN。合法名称保持，过限拒绝，其余既有回归不变。
- Failure returns to: §7 对应生产校验或测试，隔离重跑。
- Completion criteria: §8 执行记录、精确路径、冻结文件无 diff、绝对无共享 DB。
- Rollback: 本提交只涉及已有名称校验与测试。回退会重新拒绝部分 Schema 合法的 Unicode 名称。
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactoryTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressProvisionCommandBO.java`, `docs/egon/plan/2026-12-02-03-55-tenant-ingress-unicode-command.md`
- Commit: `fix(tianshu): count ingress tenant names by Unicode code points`

## 8. Test, Validation, and Quality Gates

| Gate | Working directory | Command or action | Boundary | Expected evidence | Failure returns to | Requirements/manual checks |
| --- | --- | --- | --- | --- | --- | --- |
| RED/GREEN | 隔离归档 | `mvn -o -B -ntp -Dmaven.repo.local=/Users/mario/maven/repository -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DdcTenantIngressProvisionCommandFactoryTest,DdcTenantIngressDocumentValidatorTest test`，守柄另提供既有 PG 环境变量 | 真 parser/owner guard/MP | 隔离归档中的真实 Draft-07 Validator、command factory 和 JSON 冻结/原工单重放。确认 128 补充字符通过、Schema 仍拒绝 129、内部 200/201 边界正确。 | 对应 §7 文件 | PLAN-REQ-001、002 |
| Static | 工作区 | `git diff --check`、strict Plan 和精确路径检查 | Schema、SQL、老 HTTP DTO、POM 与元数据 | 全部冻结路径无 diff | §5 | MC-SCOPE-001 |

## 9. Migration, Compatibility, Rollout, and Rollback

N/A。§5 名称规则使用已发布 PostgreSQL VARCHAR(200)，READY/Outbox Hook 和 DDL 无变化。两服务最终候选按正常 Phase 4 配对验收。

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5 和 schema | Step 1 | §5、§7 | RED/GREEN | 合法最大名称保真 |
| PLAN-REQ-002 | §5.1 / T08 | Step 1 | §5、§7 | RED/GREEN、Static | 200/201 边界、原 DTO、校验组和流水证据 |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | 组件 validator 按码点而非归一化 | Step 1 | 已有类的注解默认 NONE，实际 owner 测试 | 实施人 | 必须通过 GREEN |
| RISK-002 | 真实部署验收 | Release | 当前授权只限本机 | Phase 4 | Deferred |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

覆盖 Schema→命令→owner→实际数据库的同一名称与错长拒绝。

### 12.2 Spec consistency

Frozen Schema 与所有已发布接口均保持，名称 UTF-16 扣减按实际数据库准入纠正。

### 12.3 Repository executability

查看了所有现有路径、owning method、原部署依赖及测试选择器。独立 target。

### 12.4 Test and release completeness

执行 §8 后仅提交 §5，保留其余权限、已有客户端、事务与状态。

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | §4.7、§5、§7–8 | 现三层 Admin 及生产包保持 | 实施后按 §8 留证 |
| MC-REUSE-001 | Applicable | PASS | §4.7、§5、§7–8 | JDK codePointCount 转向数据库字符语义，守柄复用已在类路径的 Hibernate Validator | 实施后按 §8 留证 |
| MC-DEP-001 | Applicable | PASS | §4.7、§5、§7–8 | POM、版本和类路径不变 | 实施后按 §8 留证 |
| MC-NAME-001 | Applicable | PASS | §4.7、§5、§7–8 | 沿用 DTO、BO、PO 和测试命名 | 实施后按 §8 留证 |
| MC-VALID-001 | Applicable | PASS | §4.7、§5、§7–8 | 只改名称长度计量，验证相同调用链、失败边界及 owner 语义 | 实施后按 §8 留证 |
| MC-MODEL-001 | Applicable | PASS | §4.7、§5、§7–8 | 现有 POJO、Java record 与字段保持 | 实施后按 §8 留证 |
| MC-CONVERT-001 | Not applicable | N/A | §4.7、§5、§7–8 | 没有新增模型、Converter 或映射变更 | 实施后按 §8 留证 |
| MC-LOG-001 | Not applicable | N/A | §4.7、§5、§7–8 | 无字段日志与新增日志路径 | 实施后按 §8 留证 |
| MC-BEAN-001 | Not applicable | N/A | §4.7、§5、§7–8 | 无新 Bean 或注入变化 | 实施后按 §8 留证 |
| MC-UTIL-001 | Applicable | PASS | §4.7、§5、§7–8 | JDK 和既有 Validation Provider，无额外工具依赖 | 实施后按 §8 留证 |
| MC-JSON-001 | Applicable | PASS | §4.7、§5、§7–8 | 原 JSON、名称字符保留，其它字段和已批准枚举不变 | 实施后按 §8 留证 |
| MC-TIME-001 | Not applicable | N/A | §4.7、§5、§7–8 | 名称计量不涉及时间、时区、精度或持久时点 | 实施后按 §8 留证 |
| MC-CONFIG-001 | Not applicable | N/A | §4.7、§5、§7–8 | 没有 profile、配置键和运行时参数语义变更 | 实施后按 §8 留证 |
| MC-PATTERN-001 | Not applicable | N/A | §4.7、§5、§7–8 | 一个已有字段的直接验证，无策略分派 | 实施后按 §8 留证 |
| MC-SCOPE-001 | Applicable | PASS | §4.7、§5、§7–8 | 精确路径，Schema、POM、SQL、旧 HTTP DTO 均无改动 | 实施后按 §8 留证 |
| MC-TEST-001 | Applicable | PASS | §4.7、§5、§7–8 | 实际 RED、Schema→工单和守柄真实 MP 以及原范围回归 | 实施后按 §8 留证 |
| MC-BLOCKER-001 | Applicable | PASS | §4.7、§5、§7–8 | 无额外架构、依赖或生产环境授权；计划审查后开始生产编辑 | 实施后按 §8 留证 |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

保留 existing BO/PO/record，本机 validator 工作不增加应用操作与 Outbox 状态，不添加 CQE 类型、事务、权限或数据写入。依照现有 Admin 分层与 tenant owner 业务事务。

## Backend generation and dependency evidence

无新模板、模型或迁移，现有 Java 或 Validator 能力满足范围。

## Baseline reproduction

在 bd9901b 的隔离归档执行 31 项。既有真实 Schema 测试 26 项通过。实际 Schema→factory 测试在成功解析后产生预期的 TENANT_INGRESS_OWNER_COMMAND_INVALID，另一个补充码点内部上限测试在 factory 同样失败，另有 3 个原 factory 测试通过。显示为 2 个测试 error，均为预期业务异常，0 跳过。

## Step 1 execution evidence

父任务批准精确三路径。JDK 25、隔离源码、离线 Maven 运行 36 项，0 失败、0 错误、0 跳过。真实 Draft-07 接受 128 个补充字符，工单创建、原材料封存、重读和摘要校验保留名称文本。直接工单 200 码点通过、201 返回既有 400。Schema 测试仍拒绝 129，材料工厂回归通过。Schema 与规范原件逐字节相同，SHA-256 `0c4e12a8c4a44d361c961001b8829649fffcbd38091b8661dc09300868582fbd`。未连接共享数据库或发布制品。

### Executed Manual Checks

| Check ID | Result | Evidence |
| --- | --- | --- |
| MC-ARCH-001 | PASS | 原 Admin BO 与 factory 边界保持 |
| MC-REUSE-001 | PASS | 复用 Java String、Schema 配置、parser 与材料 codec |
| MC-DEP-001 | PASS | POM 无 diff、离线编译 |
| MC-NAME-001 | PASS | 原命名 record 和测试类 |
| MC-VALID-001 | PASS | 128 Schema、200 owner、201 既有 400 |
| MC-MODEL-001 | PASS | 原不可变 record 及字段不变 |
| MC-CONVERT-001 | N/A | 无新增转换或领域对象 |
| MC-LOG-001 | N/A | 无日志变化 |
| MC-BEAN-001 | N/A | 无新增 Bean 或注入 |
| MC-UTIL-001 | PASS | 一处 JDK 计数 |
| MC-JSON-001 | PASS | 原材料和重放比较保真 |
| MC-TIME-001 | N/A | 无时点或时限变化 |
| MC-CONFIG-001 | N/A | 无配置文件 |
| MC-PATTERN-001 | N/A | 原直接 guard |
| MC-SCOPE-001 | PASS | 仅三批准路径，Schema/SQL/POM 保持 |
| MC-TEST-001 | PASS | 实际 RED 与 36 GREEN |
| MC-BLOCKER-001 | PASS | 各有效验收在本机成立 |

### Executed literal rules

| Literal rule | Result | Evidence |
| --- | --- | --- |
| Rule 1 | PASS | 原 BO、工厂测试命名 |
| Rule 2 | PASS | 工厂输入失败仍映射到原 400 |
| Rule 3 | PASS | 原 record 和 MapStruct 边界无变化 |
| Rule 4 | PASS | 无业务 Bean 或日志调整 |
| Rule 5 | PASS | 仅 JDK |
| Rule 6 | PASS | 原序列化和相同 Unicode 文本 |
| Rule 7 | PASS | 未触碰配置环境 |
| Rule 9 | PASS | 单条件直接计数 |
| Rule 10 | PASS | 无时间变化 |
| Rule 11 | PASS | Admin 三层及文件归属保持 |
