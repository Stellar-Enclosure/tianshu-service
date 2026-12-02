# Phase 3 tenant-ingress retry attempt state

| Field | Value |
| --- | --- |
| Document | 2026-12-02-03-12-tenant-ingress-phase3-retry-attempt.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 03:12 PST |
| Updated | 2026-12-02 03:14 PST |
| Owner | Tianshu publication implementation |
| Repository | tianshu-service |
| Scope | Explicit retry initialization of previous failed steps |
| Source Requirement | Phase 3 current FAILED retry and disposable PostgreSQL T08 owner failure recovery |
| Baseline Revision | af84458978745b3b7157f73c27eaaec252eee05b |
| Implements Spec | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9 and authorized Phase 3, source blob 62382eae2cf477a1224252ca670cc22f464f0ccb |
| Effective Specs | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [Publication acceptance](2026-12-02-02-29-tenant-ingress-phase3-publication.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | None |

## 1. Summary

Initialize previously failed operation steps when an explicit retry is accepted. A healthy wake-up arriving first can then project the current attempt while failed steps are waiting.

## 2. Target Spec and Effective Design

### 2.1 Primary target

[Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) §5, §5.1 and §7 T08.

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | Approved Phase 3 source recorded above | §5, §5.1 and T08 | Reuse successful owner results and restrict retry to current failed accepted desired |

### 2.3 Superseded or excluded content

Sibling owners retain the PostgreSQL integration fixture and worker implementation.

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5.1 and §7 T08 | Retry the current failed revision in the existing atomic command | Pending steps are ready before new hints can be delivered | Publication retry only |
| PLAN-REQ-002 | §5 and §5.1 | Preserve successful owner receipts and the prior idempotency key | Only FAILED step restarts, identical stored request digest, same revision and durable successes | Publication retry and relevant tests |

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

Reproduce missing restart in the focused retry test, then insert restart processing after both attempt CAS mutations and before any audit or per-code enqueue. Verify local candidate and release to the real PostgreSQL owner.

### 4.2 Test-first strategy

Update the existing retry unit test to require exact order and distinguish successful, pending and failed rows. The baseline assertion fails because no failed step is restarted.

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | Committed writer and physical T08 failure | Independent worker and fixture changes | Shared build directory and nonowned source | Existing retry owner and exact isolated archive |

### 4.4 Commit boundaries

One path-limited corrective commit.

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| Explicit attempt readiness | Required §5.1 | Real T08 healthy alpha projects an old FAILED bravo before its current event | Use existing beginStep status transition inside explicit retry | One ordered loop, no new storage API | Implement |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| Failed step restart | PLAN-REQ-001, PLAN-REQ-002 | Real T08 and existing retry test action order | Existing repository steps and beginStep APIs | Current active attempt with PENDING failed operations | Worker projection and recovery | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| ARCH | Existing service, repository, mapper and short TX | §5.1 | Reuse the owning retry callback under config and task lock | Step 1, MC-ARCH-001 |
| REUSE | beginStep already restarts FAILED and verifies existing digest | §5 and §5.1 | Call only for failed rows and keep successful receipts | Step 1, MC-REUSE-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| Restart failed operation | DdcTenantIngressManagementRepositoryImpl.beginStep | Existing accepted-head lock, exact request digest, FAILED to PENDING CAS | Supports approved retry | Reuse | One loop in PublicationService | Step 1, MC-REUSE-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §5 and §5.1 | Use the existing retry method and the exact test and plan paths. | §7 ordered paths | Use the existing retry method and the exact test and plan paths. | MC-NAME-001 | Step 1 | PASS |
| Rule 2 | §5 and §5.1 | Verify current FAILED task and desired before touching failed step state. | §7 ordered paths | Verify current FAILED task and desired before touching failed step state. | MC-VALID-001 | Step 1 | PASS |
| Rule 3 | §5 and §5.1 | Reuse the immutable stored step BO and its requestDigest. | §7 ordered paths | Reuse the immutable stored step BO and its requestDigest. | MC-MODEL-001 | Step 1 | PASS |
| Rule 4 | §5 and §5.1 | Existing named service and constructor dependencies. | §7 ordered paths | Existing named service and constructor dependencies. | MC-BEAN-001 | Step 1 | PASS |
| Rule 5 | §5 and §5.1 | Use existing management operations and an ordinary ordered loop. | §7 ordered paths | Use existing management operations and an ordinary ordered loop. | MC-UTIL-001 | Step 1 | PASS |
| Rule 6 | §5 and §5.1 | No change to payload, evidence shape or receipt schema. | §7 ordered paths | No change to payload, evidence shape or receipt schema. | MC-JSON-001 | Step 1 | PASS |
| Rule 7 | §5 and §5.1 | No configuration changes. | §7 ordered paths | No configuration changes. | MC-CONFIG-001 | Step 1 | PASS |
| Rule 9 | §5 and §5.1 | Redo failed rows inside retry acceptance before enqueue is called. | §7 ordered paths | Redo failed rows inside retry acceptance before enqueue is called. | MC-PATTERN-001 | Step 1 | PASS |
| Rule 10 | §5 and §5.1 | No change to existing time fields, wire or clocks. | §7 ordered paths | No change to existing time fields, wire or clocks. | MC-TIME-001 | Step 1 | N/A |
| Rule 11 | §5 and §5.1 | Keep existing Admin publication command and Egon repository. | §7 ordered paths | Keep existing Admin publication command and Egon repository. | MC-ARCH-001 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Not applicable

Reason: Only the explicit retry status transition of previously failed rows changes. Existing occurrence times, clocks, durations and conversions are preserved.

## 5. Change File Tree

- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`
- MODIFY `docs/egon/plan/2026-12-02-03-12-tenant-ingress-phase3-retry-attempt.md`

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

Use isolated af84458 Java content, preserving root and sibling uncommitted work.

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| Toolchain | Existing offline Java 25 and mvn -o | No new artifact | Isolated unit tests |
| PostgreSQL | DdcTenantIngressWorkflowPersistenceIT | Failed owner recovery and rejected real retry event inserts | Parent and sibling fixture ownership |

### 6.3 Immutable constraints and approved decisions

Accept only current FAILED task and desired. Keep same immutable revision, actor authority and request digests. Do not restart successful or pending steps. Store all new retry mutations and enqueue work within the same physical PRIMARY transaction. No schema, environment, property or DTO changes.

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | Reset immediately after both attempt CAS updates | Existing beginStep restart and new hints are already within retry TX and locked head | Explicit retry authorizes failed work exactly once and allows any code delivery order | Verify durable successes, no stale projection and transaction rollback |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Restart failed steps within retry acceptance

- Requirements: PLAN-REQ-001, PLAN-REQ-002
- Dependencies: Publication prerequisite af84458 and failed physical T08 test
- Baseline state: Incrementing retry attempt leaves failed rows visible to projection
- Observable outcome: Only FAILED rows restart before any event, at the same revision and digest
- End state: Healthy events and recovered events process within current accepted attempt
- Test-first gate: Required — updated focused ordering assertion fails on af84458
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`

- Purpose: Model successful alpha identity, pending alpha step and failed bravo authorization. Assert only bravo restarts under the retry transaction, after both attempt changes and before the first event.
- Symbols: DdcTenantIngressPublicationServiceTest.java
- Repository evidence: Existing beginStep performs a digest check and conditional FAILED restart under accepted head lock.
- Dependencies and consumers: Retry transaction, existing repository, aggregate worker projection and T08 fixture.
- Why now: Initial physical PostgreSQL retry left another code failed when a healthy event arrived first.
- Contract/signature changes: Keep existing signatures. Model successful alpha identity, pending alpha step and failed bravo authorization. Assert only bravo restarts under the retry transaction, after both attempt changes and before the first event.
- Input/output and state mapping: Same R, new attempt, failed steps PENDING, existing successful receipts retained.
- Error and edge behavior: Existing failures roll back the retry callback and Outbox together.
- Standards impact: MC-ARCH-001, MC-REUSE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves current Admin Service and Repository architecture.
- Required change: Model successful alpha identity, pending alpha step and failed bravo authorization. Assert only bravo restarts under the retry transaction, after both attempt changes and before the first event.
- Verification contribution: §8 focused and physical transaction tests.
- After this file: Include the exact change in isolated verification.

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`

- Purpose: Restart exactly FAILED steps using their original request digest in the existing retry callback, after task and desired changes and before audit and events.
- Symbols: DdcTenantIngressPublicationService.java
- Repository evidence: Existing beginStep performs a digest check and conditional FAILED restart under accepted head lock.
- Dependencies and consumers: Retry transaction, existing repository, aggregate worker projection and T08 fixture.
- Why now: Initial physical PostgreSQL retry left another code failed when a healthy event arrived first.
- Contract/signature changes: Keep existing signatures. Restart exactly FAILED steps using their original request digest in the existing retry callback, after task and desired changes and before audit and events.
- Input/output and state mapping: Same R, new attempt, failed steps PENDING, existing successful receipts retained.
- Error and edge behavior: Existing failures roll back the retry callback and Outbox together.
- Standards impact: MC-ARCH-001, MC-REUSE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves current Admin Service and Repository architecture.
- Required change: Restart exactly FAILED steps using their original request digest in the existing retry callback, after task and desired changes and before audit and events.
- Verification contribution: §8 focused and physical transaction tests.
- After this file: Include the exact change in isolated verification.

#### File 3 — `MODIFY docs/egon/plan/2026-12-02-03-12-tenant-ingress-phase3-retry-attempt.md`

- Purpose: Record PostgreSQL reproduction, focused RED and GREEN, exact Step boundaries and physical test ownership.
- Symbols: 2026-12-02-03-12-tenant-ingress-phase3-retry-attempt.md
- Repository evidence: Existing beginStep performs a digest check and conditional FAILED restart under accepted head lock.
- Dependencies and consumers: Retry transaction, existing repository, aggregate worker projection and T08 fixture.
- Why now: Initial physical PostgreSQL retry left another code failed when a healthy event arrived first.
- Contract/signature changes: Keep existing signatures. Record PostgreSQL reproduction, focused RED and GREEN, exact Step boundaries and physical test ownership.
- Input/output and state mapping: Same R, new attempt, failed steps PENDING, existing successful receipts retained.
- Error and edge behavior: Existing failures roll back the retry callback and Outbox together.
- Standards impact: MC-ARCH-001, MC-REUSE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves current Admin Service and Repository architecture.
- Required change: Record PostgreSQL reproduction, focused RED and GREEN, exact Step boundaries and physical test ownership.
- Verification contribution: §8 focused and physical transaction tests.
- After this file: Include the exact change in isolated verification.

- Validation working directory: isolated Tianshu source archive
- Verification command: `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest,DdcConfigServiceTest,DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- Expected result: Exit 0.
- Failure returns to: Service transaction or test setup.
- Completion criteria: RED and GREEN, strict Plan, exact local commit and T08 handoff.
- Rollback: Revert the scoped Step before integration if required.
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`, `docs/egon/plan/2026-12-02-03-12-tenant-ingress-phase3-retry-attempt.md`
- Commit: fix(tianshu): reset failed ingress steps before retry delivery

## 8. Test, Validation, and Quality Gates

| Gate/order | Working directory | Command or method | Scope | Expected result | Failure returns to | Requirements/runtime boundary |
| --- | --- | --- | --- | --- | --- | --- |
| RED | Isolated af84458 candidate | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest#retryUsesSameRevisionAndRestartsOnlyFailedStepsBeforeAnyHint -Dsurefire.failIfNoSpecifiedTests=false test` | Existing retry ordering | Intended failed missing beginStep assertion | Owning service | PLAN-REQ-001 |
| GREEN | Isolated candidate | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest,DdcConfigServiceTest,DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` | Retry, publish, draft, scope | Exit 0 | Owning service and unit test | All local |
| T08 | Disposable PostgreSQL fixture | Existing partial owner failure and real retry Outbox rejection | Actual PostgreSQL restart, prior receipt survival, successful retry order and rollback | Exit 0 | Sibling fixture | All runtime |
| Static | Tianshu repository | `git diff --check` and strict Plan | Exact Step paths | Exit 0 | Owning Step | All static |

## 9. Migration, Compatibility, Rollout, and Rollback

Reuse the existing managed step transition. Keep existing API, schemas, configuration and delivery wakeup shape.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5.1 and T08 | Step 1 | Files 1 and 2 | RED, GREEN and T08 | Failed rows pending before current wakeup |
| PLAN-REQ-002 | §5 and §5.1 | Step 1 | Files 1 and 2 | GREEN and T08 | Prior successes, revision and idempotency retained |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | Unit fixture only checks order and selection | T08 | Existing physical fixture uses real MP and Outbox | Parent and sibling | Run rejected retry enqueue and positive retry |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

Current failed desired is retryable with durable successful operations preserved.

### 12.2 Spec consistency

Preserve the accepted revision and original idempotent owner inputs.

### 12.3 Repository executability

Reuse verified current repository signatures and isolated Maven archives.

### 12.4 Test and release completeness

Focused order and scope plus sibling physical PostgreSQL.

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Keep existing Admin publication command and Egon repository. | Source-backed Plan | Record execution evidence |
| MC-REUSE-001 | Applicable | PASS | Reuse beginStep conditional FAILED restart and its persisted digest guard. | Source-backed Plan | Record execution evidence |
| MC-DEP-001 | Applicable | PASS | No dependency, migration or query addition. | Source-backed Plan | Record execution evidence |
| MC-NAME-001 | Applicable | PASS | Use the existing retry method and the exact test and plan paths. | Source-backed Plan | Record execution evidence |
| MC-VALID-001 | Applicable | PASS | Verify current FAILED task and desired before touching failed step state. | Source-backed Plan | Record execution evidence |
| MC-MODEL-001 | Applicable | PASS | Reuse the immutable stored step BO and its requestDigest. | Source-backed Plan | Record execution evidence |
| MC-CONVERT-001 | Not applicable | N/A | No business converter, mapper or representation change. | Source-backed Plan | Record execution evidence |
| MC-LOG-001 | Applicable | PASS | Keep accepted audit after transactional changes and expose typed existing outcomes. | Source-backed Plan | Record execution evidence |
| MC-BEAN-001 | Applicable | PASS | Existing named service and constructor dependencies. | Source-backed Plan | Record execution evidence |
| MC-UTIL-001 | Applicable | PASS | Use existing management operations and an ordinary ordered loop. | Source-backed Plan | Record execution evidence |
| MC-JSON-001 | Not applicable | N/A | No change to payload, evidence shape or receipt schema. | Source-backed Plan | Record execution evidence |
| MC-TIME-001 | Not applicable | N/A | No change to existing time fields, wire or clocks. | Source-backed Plan | Record execution evidence |
| MC-CONFIG-001 | Applicable | PASS | No configuration changes. | Source-backed Plan | Record execution evidence |
| MC-PATTERN-001 | Applicable | PASS | Redo failed rows inside retry acceptance before enqueue is called. | Source-backed Plan | Record execution evidence |
| MC-SCOPE-001 | Applicable | PASS | Exactly two Java files and the Plan. | Source-backed Plan | Record execution evidence |
| MC-TEST-001 | Applicable | PASS | Real T08 initial failure, isolated focused RED and GREEN. | Source-backed Plan | Record execution evidence |
| MC-BLOCKER-001 | Applicable | PASS | Physical Outbox rollback and delivery order verified by sibling T08. | Source-backed Plan | Record execution evidence |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

Use existing BO and repository command. No public contract change.

## Backend generation and dependency evidence

No change.

## Intent-preserving planning revisions

The parent approved this narrow corrective Step after real T08 demonstrated the ordering fault.

## Retry execution evidence

- Initial disposable PostgreSQL T08 passed six of seven checks. The current retry test observed the new bravo event skip authorization after healthy alpha finished first and projected a FAILED step from the prior attempt.
- Isolated af84458 RED ran the strengthened retry test. Its ordered verification failed because the existing command reached enqueue without calling beginStep for the durable failed row. One failure and zero errors.
- Isolated GREEN ran 49 tests with zero failures, errors and skips. The test selected one FAILED authorization, preserved the SUCCEEDED receipt and PENDING step, verified the original digest, and observed the restart after both attempt transitions and before the first new hint while the transaction callback was active.
- Runtime source checks confirmed existing beginStep validates the digest and uses the established FAILED to PENDING SQL CAS, clearing the old error and retaining identity. The fixture owner received the production file for physical PostgreSQL and Outbox retry rollback verification.

| Manual checks | Execution evidence |
| --- | --- |
| MC-ARCH-001, MC-REUSE-001, MC-NAME-001, MC-PATTERN-001 | PASS. One retry loop in the existing command, reusing the managed state transition and accepted-head lock. |
| MC-VALID-001, MC-MODEL-001 | PASS. Fixtures check existing current failed fences, unchanged revision and exact stored digest. |
| MC-DEP-001, MC-CONFIG-001, MC-SCOPE-001 | PASS. Exact two Java paths and Plan. No dependency, mapper or environment edits. |
| MC-LOG-001, MC-BEAN-001, MC-UTIL-001 | PASS. Existing audit after the state transitions, stable callback and no new wiring. |
| MC-CONVERT-001, MC-JSON-001, MC-TIME-001 | N/A. No converter, payload shape or time change. |
| MC-TEST-001, MC-BLOCKER-001 | PASS. Observed intended RED, 49 GREEN and strict scoped Plan. Physical fixture ownership documented. |

Literal rules 1, 2, 3, 4, 5, 6, 7, 9 and 11 pass on the exact source and tests. Rule 10 has no affected time boundary.
