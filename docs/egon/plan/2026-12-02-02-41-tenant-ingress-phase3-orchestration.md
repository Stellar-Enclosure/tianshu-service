# Phase 3 天枢自动开通编排与任务回执

| Field | Value |
| --- | --- |
| Document | 2026-12-02-02-41-tenant-ingress-phase3-orchestration.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 02:41 America/Los_Angeles |
| Updated | 2026-12-02 02:41 America/Los_Angeles |
| Owner | Parent integration |
| Repository | tianshu-service |
| Scope | Durable provisioning consumer and existing read DTO projection |
| Source Requirement | User explicitly approved Phase 3 source and disposable PostgreSQL execution |
| Baseline Revision | 7f7125920216e9e0c7fbc717a4e0e2de7cddf496 |
| Implements Spec | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | Phase 0 v1 plus Phase 2 and authorized Phase 3 clarification |
| Effective Specs | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [Persistence](2026-12-02-tenant-ingress-phase3-persistence.md), [Intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md), [Owner material](2026-12-02-02-25-tenant-ingress-phase3-owner-material.md), [Publication](2026-12-02-02-29-tenant-ingress-phase3-publication.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | None |

## 1. Summary

实现现有 Transactional Outbox 的受控租户入口消费和持久步骤编排，复用现有发布任务 DTO。开通完成只封存 PREPARED，不提前实现 Phase 4 发布器或真实探测。

## 2. Target Spec and Effective Design

主契约 §4.2、§5、§5.1 和 T08。来源已批准的 Phase 3：源码、隔离 PostgreSQL、本地提交，不推送或部署。已提交 scope/intake/persistence 提供控制边界和 CAS；owner client、publication 的独立工作先满足依赖后完成本 Step。

## 3. Effective Requirements and Acceptance

| Requirement | Source | Acceptance |
| --- | --- | --- |
| PLAN-REQ-001 | §5.1 | 每个 change/code/step 持久幂等；远程执行不占数据库事务 |
| PLAN-REQ-002 | §4.2 and §5.1 | head、attempt、origin、identity 校验拒绝旧回执；停用不创建身份 |
| PLAN-REQ-003 | §5.1 | 成功开通只 PREPARED/PUBLISHING；失败可重试且保存逐项结果 |
| PLAN-REQ-004 | §4.2 | 严格 Outbox 信封、固定控制身份和已有技术重试 |
| PLAN-REQ-005 | §5 and T08 | 现有 UI DTO 投影逐租户进展，无伪造 workload/Pod 证据 |

## 4. Implementation Strategy and Dependency Order

先在基线查询中复现缺少 tenant targets，再添加严格 reader、durable pipeline、消费边界与只读投影。保持现有传统 Service/Repository/Mapper 层。独立 worker 适配由另一个已审阅 Step 负责，不在此文件范围内。

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| Durable owner pipeline | Required §5.1 | Management repository has steps and CAS but no orchestration | Existing repository and HTTP port | One use-case, no new generic runner | Implement |
| Accepted reader | Required §5.1 | Publisher and worker both need same digest boundary | One component using existing fixed schema | No extra storage or API | Reuse fixed parser |
| UI progress | Required §5 | Existing targets DTO can contain opaque binding IDs | Existing MapStruct task converter | No DTO or frontend change | Add projection |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| Consumer and pipeline | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Scoped event, durable failure and stale callbacks | Committed persistence and intake, verified owner/publication APIs | PREPARED snapshot and durable receipts | Worker | Step 1 |
| Task projection | PLAN-REQ-005 | Baseline reserved task lacks per-code targets | Task converter and committed repository | Existing DTO with honest pending reasons | Existing query | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| Architecture and injection | Existing native service and named repository | Existing traditional Admin | Named beans, final qualified dependencies and generated Autowired constructor | Step 1 MC-ARCH-001 and MC-BEAN-001 |

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision |
| --- | --- | --- | --- | --- |
| Persistence and CAS | DdcTenantIngressManagementRepository | beginStep, completeStep, changeDesiredState, sealSnapshot | Current-head protected methods | Reuse |
| Local PRIMARY TX | ddcNativeRolloutTransactionTemplate | Existing native rollout same host DataSource | Required propagation and no read-only writes | Reuse short transactions |
| CQE transport | DeliveryHandler and DeliveryResult | Existing DdcConfigDispatchDeliveryHandler | Existing technical lifecycle and retries | New channel-specific handler only |
| Input and material | Fixed schema validator and TenantIngressMaterialCodec | Existing immutable BO, canonicalBytes, digest | Complete input and runtime validation | Reuse |
| Model conversion | DdcPublishTaskResultConverter | Existing BaseForwardConverter MapStruct | Reuse mutable task-to-DTO conversion | No new converter |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §4.2/5.1 | §4.7 source evidence | §7 paths | Semantic Services, Handler and immutable value records | Focused regression and MC | Step 1 | PASS design |
| Rule 2 | §4.2/5.1 | §4.7 source evidence | §7 paths | Consumer constraints once and stateful service invariants | Focused regression and MC | Step 1 | PASS design |
| Rule 3 | §4.2/5.1 | §4.7 source evidence | §7 paths | Deep immutable contexts and existing mutable BO models | Focused regression and MC | Step 1 | PASS design |
| Rule 4 | §4.2/5.1 | §4.7 source evidence | §7 paths | Named beans with explicit Lombok constructor injection | Focused regression and MC | Step 1 | PASS design |
| Rule 5 | §4.2/5.1 | §4.7 source evidence | §7 paths | JDK, Spring and existing codec reuse | Focused regression and MC | Step 1 | PASS design |
| Rule 6 | §4.2/5.1 | §4.7 source evidence | §7 paths | Boot Jackson and exact event canonical contract | Focused regression and MC | Step 1 | PASS design |
| Rule 7 | §4.2/5.1 | §4.7 source evidence | §7 paths | Existing parameterized control/provisioning configuration | Focused regression and MC | Step 1 | PASS design |
| Rule 9 | §4.2/5.1 | §4.7 source evidence | §7 paths | Durable ordered pipeline and fixed step actions | Focused regression and MC | Step 1 | PASS design |
| Rule 10 | §4.2/5.1 | §4.7 source evidence | §7 paths | Injected Clock, UTC task instants and java.time | Focused regression and MC | Step 1 | PASS design |
| Rule 11 | §4.2/5.1 | §4.7 source evidence | §7 paths | Traditional layers and existing real Transactional Outbox | Focused regression and MC | Step 1 | PASS design |

### 4.9 Time semantics and conversion contract

Time contract: Required

| Time ID | Fields/symbols | Semantics | Java/runtime type | Storage policy | Wire policy | Business zone source | Display zone source | Boundary / DST rules | Precision / Clock | Compatibility | Verification |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TIME-001 | event.occurredAt | Occurred instant | Instant | UTC instant | UTC Z | Not applicable: absolute instant | Not applicable: machine event | Independent of host zone and DST | ddcPublishClock | Frozen event schema | Step 1 TEST-004 fixed clock consumer |

## 5. Change File Tree

- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningServiceTest.java`
- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/notification/DdcTenantIngressDeliveryHandlerTest.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningService.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/notification/DdcTenantIngressDeliveryHandler.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressTaskProjection.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryServiceTest.java`
- CREATE `docs/egon/plan/2026-12-02-02-41-tenant-ingress-phase3-orchestration.md`

## 6. Prerequisites, Constraints, and Plan Clarifications

必须先满足每个依赖 Step 的 Committed 或 Satisfied at baseline。RED 可在已提交基线上执行。所有共享构建在隔离 archive，保护四前端与候选。新增 reader 使 lite worker 不依赖发布命令服务。停用已知/未知身份均只记录 DISABLED_LOCAL，先前封存快照由 fence 停续租；无新租约或 SERVING。已有 FAILED 的当前 code 不因相同事件重投自行重试，明确 retry 增 attempt 后才允许重启步骤。任务 FAILED 时其他 code 可继续完成当前 attempt。所有 callback 先锁固定 config 再读 task，验证 full scope、desiredR/attempt/eventId。成功步骤回执不可重写。

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Deliver guarded provisioning and honest task progress

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005
- Dependencies: Publication ac67cc3/af84458 transfers reader and Event; intake/persistence/owner committed prerequisites
- Baseline state: 7f71259 has input and persistence without consumer
- Observable outcome: Durable owner pipeline and per-code read-only progress
- End state: Current events prepare material and failures persist for explicit retry
- Test-first gate: Required — existing reserved task projection has no tenant target
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningServiceTest.java`

- Purpose: Durable orchestration regression.
- Symbols: DdcTenantIngressProvisioningServiceTest.
- Repository evidence: Existing native handler has no owner workflow; new management repository has guarded steps.
- Dependencies and consumers: §4.6 and preceding file owner boundaries; named ingress factory/repository services.
- Why now: Establish the boundary before the consumer or close regression after integration.
- Contract/signature changes: Prove the current task projection cannot report tenant progress before adding production. Then verify no SQL around owner calls, same origin replay, stale attempt and revision callbacks, cross-receipt ID rejection, durable failures, retry reuse, disabled no create, PREPARED only and two-code progress.
- Input/output and state mapping: §6 current-head, immutable material, event and existing DTO invariants.
- Error and edge behavior: Stable safe error codes; reject stale identity/head and never report runtime success.
- Required change: Prove the current task projection cannot report tenant progress before adding production. Then verify no SQL around owner calls, same origin replay, stale attempt and revision callbacks, cross-receipt ID rejection, durable failures, retry reuse, disabled no create, PREPARED only and two-code progress.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-BEAN-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11 as §4.8, immutable contexts, existing converters, no new dependency or DDL.
- Verification contribution: TEST-001 through TEST-004 according to owner.
- After this file: Declared boundary is available and source scope remains isolated.

#### File 2 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/notification/DdcTenantIngressDeliveryHandlerTest.java`

- Purpose: Strict incoming Outbox boundary.
- Symbols: DdcTenantIngressDeliveryHandlerTest.
- Repository evidence: Existing DdcConfigDispatchDeliveryHandler validates matching header, route and payload facts.
- Dependencies and consumers: §4.6 and preceding file owner boundaries; named ingress factory/repository services.
- Why now: Establish the boundary before the consumer or close regression after integration.
- Contract/signature changes: Verify exact six-field event and envelope, duplicate/unknown JSON and wrong schema/header/tenant/destination rejection. Derive trusted owner mapping from configuration and restore caller MDC.
- Input/output and state mapping: §6 current-head, immutable material, event and existing DTO invariants.
- Error and edge behavior: Stable safe error codes; reject stale identity/head and never report runtime success.
- Required change: Verify exact six-field event and envelope, duplicate/unknown JSON and wrong schema/header/tenant/destination rejection. Derive trusted owner mapping from configuration and restore caller MDC.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-BEAN-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11 as §4.8, immutable contexts, existing converters, no new dependency or DDL.
- Verification contribution: TEST-001 through TEST-004 according to owner.
- After this file: Declared boundary is available and source scope remains isolated.

#### File 3 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningService.java`

- Purpose: Durable owner workflow.
- Symbols: DdcTenantIngressProvisioningService.
- Repository evidence: Repository begin/finish steps require current accepted head and CAS; command factory preserves origin.
- Dependencies and consumers: §4.6 and preceding file owner boundaries; named ingress factory/repository services.
- Why now: Establish the boundary before the consumer or close regression after integration.
- Contract/signature changes: Use a durable step pipeline. Lock fixed configuration first and verify desired/task tuple, event identity, current revision and attempt for every operation. Execute only canonical owner commands outside SQL. Resume immutable origin if its create never ran; compare authenticated identity/client receipts. Seal real material and READY atomically. Persist business failure without reporting task SUCCESS and allow other tenant codes to finish. Technical errors retry via existing Outbox.
- Input/output and state mapping: §6 current-head, immutable material, event and existing DTO invariants.
- Error and edge behavior: Stable safe error codes; reject stale identity/head and never report runtime success.
- Required change: Use a durable step pipeline. Lock fixed configuration first and verify desired/task tuple, event identity, current revision and attempt for every operation. Execute only canonical owner commands outside SQL. Resume immutable origin if its create never ran; compare authenticated identity/client receipts. Seal real material and READY atomically. Persist business failure without reporting task SUCCESS and allow other tenant codes to finish. Technical errors retry via existing Outbox.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-BEAN-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11 as §4.8, immutable contexts, existing converters, no new dependency or DDL.
- Verification contribution: TEST-001 through TEST-004 according to owner.
- After this file: Declared boundary is available and source scope remains isolated.

#### File 4 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/notification/DdcTenantIngressDeliveryHandler.java`

- Purpose: Outbox consumer.
- Symbols: DdcTenantIngressDeliveryHandler.
- Repository evidence: Existing DeliveryHandler SPI with delivery retry and terminal result.
- Dependencies and consumers: §4.6 and preceding file owner boundaries; named ingress factory/repository services.
- Why now: Establish the boundary before the consumer or close regression after integration.
- Contract/signature changes: Reject malformed route/envelope before deriving the fixed control owner from registry; never trust event body or header as tenant authority. Invoke workflow in restored context. Durable business failure is delivered, infrastructure failure retries; stale events are harmless.
- Input/output and state mapping: §6 current-head, immutable material, event and existing DTO invariants.
- Error and edge behavior: Stable safe error codes; reject stale identity/head and never report runtime success.
- Required change: Reject malformed route/envelope before deriving the fixed control owner from registry; never trust event body or header as tenant authority. Invoke workflow in restored context. Durable business failure is delivered, infrastructure failure retries; stale events are harmless.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-BEAN-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11 as §4.8, immutable contexts, existing converters, no new dependency or DDL.
- Verification contribution: TEST-001 through TEST-004 according to owner.
- After this file: Declared boundary is available and source scope remains isolated.

#### File 5 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressTaskProjection.java`

- Purpose: Read-only per-tenant projection.
- Symbols: DdcTenantIngressTaskProjection.
- Repository evidence: Current DdcPublishTaskQueryService only understands workload manifests.
- Dependencies and consumers: §4.6 and preceding file owner boundaries; named ingress factory/repository services.
- Why now: Establish the boundary before the consumer or close regression after integration.
- Contract/signature changes: Project canonical accepted codes and durable steps through existing targets/reason fields. No K8s calls, writes, Pod evidence or APPLIED state. Validate scoped task and detect superseded head; fail closed to unknown evidence.
- Input/output and state mapping: §6 current-head, immutable material, event and existing DTO invariants.
- Error and edge behavior: Stable safe error codes; reject stale identity/head and never report runtime success.
- Required change: Project canonical accepted codes and durable steps through existing targets/reason fields. No K8s calls, writes, Pod evidence or APPLIED state. Validate scoped task and detect superseded head; fail closed to unknown evidence.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-BEAN-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11 as §4.8, immutable contexts, existing converters, no new dependency or DDL.
- Verification contribution: TEST-001 through TEST-004 according to owner.
- After this file: Declared boundary is available and source scope remains isolated.

#### File 6 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryService.java`

- Purpose: Integrate existing UI read contract.
- Symbols: DdcPublishTaskQueryService.
- Repository evidence: project currently materializes workload baseline before other feature discrimination.
- Dependencies and consumers: §4.6 and preceding file owner boundaries; named ingress factory/repository services.
- Why now: Establish the boundary before the consumer or close regression after integration.
- Contract/signature changes: Branch controlled ingress before native manifest processing. Use optional provider for baseline archive assemblies and preserve existing authorization. Missing feature projection returns explicit unavailable evidence without ordinary rollout.
- Input/output and state mapping: §6 current-head, immutable material, event and existing DTO invariants.
- Error and edge behavior: Stable safe error codes; reject stale identity/head and never report runtime success.
- Required change: Branch controlled ingress before native manifest processing. Use optional provider for baseline archive assemblies and preserve existing authorization. Missing feature projection returns explicit unavailable evidence without ordinary rollout.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-BEAN-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11 as §4.8, immutable contexts, existing converters, no new dependency or DDL.
- Verification contribution: TEST-001 through TEST-004 according to owner.
- After this file: Declared boundary is available and source scope remains isolated.

#### File 7 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryServiceTest.java`

- Purpose: Existing DTO and query regression.
- Symbols: DdcPublishTaskQueryServiceTest.
- Repository evidence: Existing query tests manually construct service and cover native observations.
- Dependencies and consumers: §4.6 and preceding file owner boundaries; named ingress factory/repository services.
- Why now: Establish the boundary before the consumer or close regression after integration.
- Contract/signature changes: Update explicit constructors for optional projection provider, add genuine baseline RED that reserved target evidence currently becomes generic UNKNOWN, then assert per-code PUBLISHING and failure reasons without observation calls.
- Input/output and state mapping: §6 current-head, immutable material, event and existing DTO invariants.
- Error and edge behavior: Stable safe error codes; reject stale identity/head and never report runtime success.
- Required change: Update explicit constructors for optional projection provider, add genuine baseline RED that reserved target evidence currently becomes generic UNKNOWN, then assert per-code PUBLISHING and failure reasons without observation calls.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-BEAN-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11 as §4.8, immutable contexts, existing converters, no new dependency or DDL.
- Verification contribution: TEST-001 through TEST-004 according to owner.
- After this file: Declared boundary is available and source scope remains isolated.

- Validation working directory: Tianshu isolated archive containing exact owned candidate and committed prerequisites through af84458.
- Verification command: `mvn -B -o -Dmaven.repo.local=/Users/mario/maven/repository -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressProvisioningServiceTest,DdcTenantIngressDeliveryHandlerTest,DdcPublishTaskQueryServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`.
- Expected result: Required RED captured; GREEN has no failures or skips.
- Failure returns to: Exact owning service, event or query path.
- Completion criteria: Current-head and receipt behavior, strict Plan and individual MC/Rule checks pass.
- Rollback: Revert exact Step commit, preserving other commits; no database migration here.
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningServiceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/notification/DdcTenantIngressDeliveryHandlerTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/notification/DdcTenantIngressDeliveryHandler.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressTaskProjection.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryService.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryServiceTest.java`.
- Commit: `feat(tianshu): reconcile tenant ingress provisioning durably`.

## 8. Test, Validation, and Quality Gates

| Test | Required evidence |
| --- | --- |
| TEST-001 | Baseline query RED and candidate per-code progress, no observation/manifests |
| TEST-002 | Durable step success and explicit failure retry, origin recovery, disabled local |
| TEST-003 | Stale head/attempt callbacks and cross-receipt ID mismatch, no HTTP transaction |
| TEST-004 | Exact event/headers/destination, trusted mapping, invalid payload and technical retry |

Parent T08 later uses actual disposable PostgreSQL MP and Outbox, with accepted publication rollback/fences. Loopback owner HTTP and real owner PG fixtures are independent dependency evidence. This Step does not claim live cross-service or cluster acceptance.

## 9. Migration, Compatibility, Rollout, and Rollback

No new DDL, dependency or environment values. Existing 7f71259 managed migration owns tables. Default-off provisioning properties stay shared across profiles. Worker wiring is a separate Step; real credentials and endpoints enter Phase 4 only. Revert this exact code commit for a source rollback; database rollback follows Phase 4 backup plan.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Step | Check |
| --- | --- | --- |
| PLAN-REQ-001 | 1 | TEST-002 and TEST-003 |
| PLAN-REQ-002 | 1 | TEST-002 and TEST-003 |
| PLAN-REQ-003 | 1 | TEST-001 and TEST-002 |
| PLAN-REQ-004 | 1 | TEST-004 |
| PLAN-REQ-005 | 1 | TEST-001 |

## 11. Risks, Blockers, and User Decisions

| Item | Owner | Impact | Response | Status |
| --- | --- | --- | --- | --- |
| Worker and owner configuration | Independent adapter Step | Explicit lite worker imports | Integrate and test before Phase 3 final | Local dependency |
| Real Gateway/Pod and live owner tuples | Phase 4 | Source proof cannot establish runtime cutover | Parameterized protected deployment and full acceptance later | User deferred |

## 12. Review and Acceptance

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-REUSE-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-DEP-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-NAME-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-VALID-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-MODEL-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-CONVERT-001 | Not applicable | N/A | Existing task converter retained; no new independent conversion | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-LOG-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-BEAN-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-UTIL-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-JSON-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-TIME-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-CONFIG-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-PATTERN-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-SCOPE-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-TEST-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |
| MC-BLOCKER-001 | Applicable | PASS | Exact §7 paths, §4.7 reuse and §8 behavior gates | Requirement mapped to owned path and proof | Verify candidate before commit |

### 12.6 Final verdict

PASS — Ready for user review

## 13. Execution evidence

User Phase 3 authorization permits this exact internal realization. Parent reviewed dependency ordering and existing repository boundaries; no new public protocol or authorization is introduced. Reader transferred unchanged to publication ac67cc3, whose validator tests cover the immutable input boundary. Baseline projection behavior RED at 7f71259: expected one target, actual zero, one assertion failure and no errors in /tmp/tianshu-orchestrator-red2.log. Original scope-protected direct detail probe was a setup error and is not RED evidence.

Plan clarification: persist empty task targets to obey the historical maximum of 32 workload targets; derive up to100 tenant target rows read-only from accepted input and step tables. On first runtime seal enqueue a distinct six-field hint in the same local transaction, using a deterministic derived prepared event identity. Duplicate READY delivery does not enqueue again; current head/attempt fences both event types. Owner source uses the same real TransactionalOutbox, not another dispatcher.


### 13.1 Independent execution checks

| Check | Applicability | Result | Evidence |
| --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Four production files retain existing Service and DeliveryHandler owners. MP repositories and native TX remain prerequisites, no layer or module was added. |
| MC-REUSE-001 | Applicable | PASS | Reuses management CAS, fixed schema reader, canonical codec, current owner transport, typed registry/context and real TransactionalOutbox. |
| MC-DEP-001 | Applicable | PASS | No POM or dependency changes in this Step. Existing Spring, Jakarta and Outbox artifacts compile offline. |
| MC-NAME-001 | Applicable | PASS | ProvisioningService, DeliveryHandler, TaskProjection and immutable CurrentVO express actual roles. |
| MC-VALID-001 | Applicable | PASS | Handler exact envelope/tree validation and single event Jakarta constraint invocation; invalid scalars/duplicates/unknowns and matching owner headers are tested. Service owns current-head state checks. |
| MC-MODEL-001 | Applicable | PASS | CurrentVO holds only immutable desired/intent/document/tenant values and no mutable task across HTTP. Existing mutable task/DTO classes retain their Lombok model. |
| MC-CONVERT-001 | Not applicable | N/A | Existing DdcPublishTaskResultConverter still maps the task. No independent Converter or mutable entity mapping was introduced. The projection derives receipt facts directly into existing target values. |
| MC-LOG-001 | Applicable | PASS | Business services and handler use Slf4j. Only event ID and failure class are logged; owner payloads and underlying messages do not escape. |
| MC-BEAN-001 | Applicable | PASS | Stable named beans and RequiredArgsConstructor with explicit Autowired. Qualified native TX, owner/mapper/clock providers resolve in the real publisher context. Query archive constructor uses an empty typed provider. |
| MC-UTIL-001 | Applicable | PASS | JDK UUID/UTF8/java.time and existing canonical JSON/context utilities only. No custom generic runner or timer. |
| MC-JSON-001 | Applicable | PASS | Frozen numeric six-field event; canonical stored commands and receipts; input/runtime digests use shared codec. Persisted task targets stay empty under historical constraint. |
| MC-TIME-001 | Applicable | PASS | Event is Instant with UTC Z; task changedAt uses LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC). Fixed clocks and malformed timestamp tests cover the boundary. |
| MC-CONFIG-001 | Applicable | PASS | No profile YAML touched. Provisioning service uses existing default-off typed property; handler registers channel without creating network service. |
| MC-PATTERN-001 | Applicable | PASS | Durable step template separates begin, external action and current-head completion. Immutable origin proof, retry receipt reuse and local seal are explicit pipeline phases. |
| MC-SCOPE-001 | Applicable | PASS | Seven source/test paths plus this Plan only; accepted reader transferred to ac67cc3 prerequisite. Four frontends, candidates and sibling edits are excluded. |
| MC-TEST-001 | Applicable | PASS | Genuine baseline projection RED, focused 31-case final suite and independent actual PG T08/worker evidence. Fixture command IDs/apps/domain were corrected to the real frozen contract without changing production validation. |
| MC-BLOCKER-001 | Applicable | PASS | Local Step gates close; live owner calls, runtime route probe and actual migration/deployment remain Phase 4 prerequisites. |

### 13.2 Independent literal rule checks

| Rule | Applicability | Result | Evidence |
| --- | --- | --- | --- |
| Rule 1 | Applicable | PASS | Semantic Service, Handler and value-carrier names in exact source inventory. |
| Rule 2 | Applicable | PASS | One consumer input boundary with constraints, then stateful head/attempt/identity checks at owning transactions. |
| Rule 3 | Applicable | PASS | Immutable CurrentVO only, existing mutable DTO/task Lombok and existing MapStruct converter preserved. |
| Rule 4 | Applicable | PASS | Named Slf4j beans with final dependencies, explicit generated Autowired constructor and selected qualifiers. |
| Rule 5 | Applicable | PASS | JDK and approved shared component utilities only, no new dependency. |
| Rule 6 | Applicable | PASS | Boot Jackson2 tree and frozen codec protocol, no enum ordinal or incidental name encoding. |
| Rule 7 | Applicable | PASS | Existing typed provisioning/control keys and shared defaults; no profile divergence. |
| Rule 9 | Applicable | PASS | Durable step pipeline templates and functional external actions express the real retry/transaction boundary. |
| Rule 10 | Applicable | PASS | Clock/Instant/LocalDateTime/ZoneOffset.UTC and monotonic behavior in reused HTTP client. |
| Rule 11 | Applicable | PASS | Traditional existing architecture, real Egon repository prerequisites and TransactionalOutbox enqueue in the sealing transaction. |
