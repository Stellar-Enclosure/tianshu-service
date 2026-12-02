# Phase 3 T08 PostgreSQL workflow acceptance

| Field | Value |
| --- | --- |
| Document | 2026-12-02-02-58-tenant-ingress-phase3-t08-persistence.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 02:58 America/Los_Angeles |
| Updated | 2026-12-02 03:29 America/Los_Angeles |
| Owner | Tianshu T08 PostgreSQL verification |
| Repository | tianshu-service |
| Scope | Disposable PostgreSQL acceptance fixture through production publication, management and Outbox |
| Source Requirement | User Phase 3 authorization and parent T08 ownership assignment |
| Baseline Revision | 365bbe9795e2d356da84ad32c52223dc33e82a4b and locked sibling publication/orchestration candidates |
| Implements Spec | [Tenant ingress technical contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9244e5d14fc4788c4f7e0403edcb51f4fb, §4.2, §5, §5.1 and T08 |
| Effective Specs | [Tenant ingress technical contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [Persistence](2026-12-02-tenant-ingress-phase3-persistence.md), [Publication](2026-12-02-02-29-tenant-ingress-phase3-publication.md), [Orchestration](2026-12-02-02-41-tenant-ingress-phase3-orchestration.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | [Owner material](2026-12-02-02-25-tenant-ingress-phase3-owner-material.md) |

## 1. Summary

Add one PostgreSQL acceptance fixture around the actual Tianshu workflow. It uses Egon MP, managed migrations, the actual config, management and snapshot repositories, the real Transactional Outbox enqueue path, and the actual delivery handler. The fixture only replaces remote identity and authorization ports with deterministic typed behavior. It uses independent physical JDBC observations for facts and fault injection.

## 2. Target Spec and Effective Design

The acceptance Command enters `DdcTenantIngressPublicationService.publish` with the real reserved-document USER policy, fixed metadata and current draft version. Published head, prior desired, permanent reservation, task, input material and every acceptance-event write share one mapped PRIMARY. The first READY seal uses the same PRIMARY and transaction manager for the material, READY receipt and a distinct corresponding prepared event. `retry` advances attempt under the same control rules. Feed uses actual `DdcTenantIngressLeaseService.resolve`. `DdcConfigService.rollback` restores historical draft content at the next draft version and a separate publish yields a strictly higher accepted revision and fence.

Use `DdcConfigDeliveryPersistenceIT.runner` / `initializeSchema` as the setup pattern for Spring and `DdcPersistenceMigrationCli.initialize`, adapted in the new test because its helpers are private. The fixture's exact topology still comes from `egon-tianshu-persistence.yml`. If the existing Outbox manifest has queue member/lease tables, use the existing disposable-only route additions from that integration test. Use the real MP `TransactionalOutbox` and physical `egon_outbox.egon_cola_outbox_message`. Reuse the production Admin dispatcher configuration so the registered ingress producer channel is excluded from after-commit dispatch, and disable scheduled polling. This keeps replay deterministic without replacing enqueue or the delivery handler. Invoke the real named handler through `DeliveryContext` from physical rows. The assertions concern business effect and enqueue atomicity. Technical polling, cluster leases and route rollout remain separately owned.

PostgreSQL accepts a successful first request as the positive control. A test-only CHECK constraint then rejects exactly the second event destination of a two-event command inside the real database. A nontransactional sequence witnesses both ordered insert attempts even though the service intentionally sanitizes the PostgreSQL error. This reveals a false early failure or any partial commit. Persisted-state comparisons include full stable row content and task/audit/Outbox footprints. Use local fake remote responses only after asserting they run without actual SQL transaction. An intentionally stalled callback uses a latch and bounded timeouts so the competing publication can commit without a polling sleep.

## 3. Effective Requirements and Acceptance

| Requirement | Source | Acceptance |
| --- | --- | --- |
| PLAN-REQ-001 | §5 and T08 | Omission of an accepted code returns 409 with no changed database row or owner call. Foreign ownership and principal cannot bypass the reservation. |
| PLAN-REQ-002 | §4.2 and §5.1 | Acceptance and real Outbox enqueue commit on one PRIMARY. A second event insert failure rolls back the first event, desired, config, intents, task and audit. Failure of the prepared-event insert also rolls back that material and READY receipt. |
| PLAN-REQ-003 | §4.2 and T08 | Explicit disable increases fence and authoritative lease stops old Serving R. Historical rollback remains draft-only and separately published R is higher. |
| PLAN-REQ-004 | §5.1 and T08 | Owner failure persists failed task and successful independent steps. Retry reuses receipts and only seals PREPARED. Unknown origin and stale concurrent callback use real head/attempt fencing. |

## 4. Implementation Strategy and Dependency Order

First establish a fresh, single loopback PostgreSQL database with real managed schema, static test Snowflake allocation, actual access and named producer/handler beans. Then verify the complete acceptance and recovery paths. The Phase 2 lease, owner wire and repository-concurrency tests remain independently reusable. Return representative holder/sword receipts through the typed owner port fixture. The real owner applications are covered by their separate integration Steps.

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Decision |
| --- | --- | --- | --- |
| Physical acceptance atomicity | Required §4.2/5.1 | DdcConfigDeliveryPersistenceIT tests native config, existing ingress management test covers repository-only | Drive actual ingress Command and inject real Outbox SQL constraint |
| Disable and higher revision | Required §4.2/T08 | Real lease authority and management fence exist | Use actual writer, lease and rollback. In the fixture mark existing PREPARED as SERVING to model an already live Phase 2 entry |
| Partial owner outcome and retry | Required §5.1/T08 | Owner port and durable step API exist | Real consumer/repo, typed external fixture. Observed rows prove previous successes are retained |
| Generated unknown origin and stale acceptance | Required §5.1 | Current intent freezes command before any external execute. Delayed callbacks cross the transaction boundary | Race actual contexts via bounded latch and commit current head while prior reply in progress |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Prerequisites | Step |
| --- | --- | --- | --- | --- |
| Physical fixture | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | A real CHECK breach produces SQLSTATE 23514 and the positive control succeeds when the constraint is removed | Existing managed Migrations, DdcConfigDeliveryPersistenceIT runner pattern, local PG 18, three related owner Plans | Step 1 |
| Actual application cases | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Full-row deltas and call traces distinguish omitted, rolled back, superseded, failed, retried and PREPARED paths | DdcTenantIngressPublicationService, DdcConfigService, DdcTenantIngressDeliveryHandler, DdcTenantIngressProvisioningService, actual repositories | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision |
| --- | --- | --- |
| Architecture | Admin traditional Service/Repository/Mapper, Outbox as technical infrastructure | A test-only fixture proves the production boundary without modifying it |
| Transactions | DdcOutboxConfiguration.ddcPublishTransactionTemplate, DdcConfigDeliveryPersistenceConfiguration native transaction and Outbox mapper | Reuse those beans and real same database through actual DataSourceTransactionManager |
| Runtime material | DdcTenantIngressMaterialFactory, producer and resolver | Shared canonical codecs and existing validators read/write manifests |
| Authority | DdcTenantIngressAccessPolicy and DdcTenantIngressScopeIsolationTest | Real policy, test synthetic principal and fixed matching registry. No access mock |

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision |
| --- | --- | --- | --- | --- |
| Disposable database | DdcConfigDeliveryPersistenceIT | createNativeDatabase, ownedPrimary and initializeSchema | Private setup helpers | Copy minimal guarded setup in new fixture, using same managed CLI |
| Real MP | DdcTenantIngressManagementPersistenceTest | Context runner and real Schema ready/mapper repositories | Direct repository invocation only | Wire same concrete implementations and scanner |
| Outbox fault | DdcConfigDeliveryPersistenceIT | Real Postgres CHECK on physical Outbox table | Native command only | Apply same pattern with second ingress destination and full rollback witness |
| Owner delivery | DdcTenantIngressDeliveryHandler and existing DeliveryContext | Fixed versioned route and source event | Remote identity and authorization are separate apps | Real event row delivery and typed external port fixture |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Name assertions and test roles by real effects. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 2 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Use real Spring access policy, managed database constraints and scope-bound requests. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 3 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Use immutable Event, command and locally captured verification facts alongside the actual repository shape. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 4 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Wire qualified Spring beans and avoid logging fixtures or credentials. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 5 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Reuse existing Outbox, migration, repository, Jackson, JDBC and JUnit support. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 6 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Use Boot-compatible Jackson with actual payload schema and existing type converters. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 7 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Keep connection settings opt-in, bounded and limited to the new loopback test database. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 9 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | Drive existing CQE producer/DeliveryHandler and assert database side effects independently. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 10 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | UTC Clock for event assertions and bounded waits for cross-thread interleaving. | strict Plan and focused PG | Step 1 | PASS design |
| Rule 11 | Effective Java/CQE contract | §4.7 existing working fixtures | §7 File 1 | One integration test in Admin persistence under the existing traditional architecture. | strict Plan and focused PG | Step 1 | PASS design |

### 4.9 Time semantics and conversion contract

Time contract: Required

| Time ID | Fields/symbols | Semantics | Java/runtime type | Storage policy | Wire policy | Business zone source | Display zone source | Boundary / DST rules | Precision / Clock | Compatibility | Verification |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TIME-001 | Outbox occurredAt | Occurred instant | Instant | UTC instant | UTC Z | Not applicable: absolute | Not applicable: no UI | Fixed event Clock | Actual publish Clock | No time policy change | Step 1 TEST-002 exact event instant |
| TIME-002 | Delivery deadline and latch | Duration | Duration | Not persisted | Internal | Not applicable: elapsed | Not applicable: test runtime | Release in finally after expected interleaving | Duration and TimeUnit | No time policy change | Step 1 TEST-005 bounded callback |

## 5. Change File Tree

- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`
- CREATE `docs/egon/plan/2026-12-02-02-58-tenant-ingress-phase3-t08-persistence.md`

## 6. Prerequisites, Constraints, and Plan Clarifications

Use a local disposable PostgreSQL process initialized exclusively for this acceptance, TCP bound only to 127.0.0.1, a random test database and permission-restricted local migration target file. Test opt-in uses `TIANSHU_TENANT_INGRESS_WORKFLOW_PG_TEST=true`, `TIANSHU_TENANT_INGRESS_WORKFLOW_PG_ADMIN_URL`, `TIANSHU_TENANT_INGRESS_WORKFLOW_PG_USER`, and optionally empty `TIANSHU_TENANT_INGRESS_WORKFLOW_PG_PASSWORD`. Require the exact loopback admin URL to the postgres maintenance DB, check PRIMARY/address, create one random owned database and drop only that created name in cleanup. Test rows represent source fixtures, no live identities, no dependency installation or deployment. Production files and sibling candidates are read only for this test owner. Overlay only the accepted workspace candidate files into a separate disposable build archive.

Existing managed defaults must remain used by the test. The test sets polling/cleanup off to control Outbox timing and uses a bounded technical execution timeout as in existing native fixture. No mock for the command, actual authority policy, transaction, repositories, managed migration or Outbox. Holding an external typed stub callback uses inter-thread latches and releases it in finally. Tests may use physical setup for the initial config row, a foreign permanent reservation and an already-live SERVING material. All acceptance, business writes, observed retries and revocation are under the real services. Never seed a path whose actual behavior is asserted.

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Verify ingress workflow on the same PostgreSQL PRIMARY

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Dependencies: Exact source baseline above, sibling Publication/Orchestration verified working APIs, installed local offline dependencies, approved isolated PostgreSQL.
- Baseline state: Source has unit tests, owner integration evidence and separate ingress management tests. No actual ingress workflow test runs required same-primary and retry path together.
- Observable outcome: Deterministic per-scenario tests report accepted events with exact metadata, actual PostgreSQL rollback on a second Outbox insert error, omit/foreign rejection, fence/lease, higher rollback revision, retry and stale receipt.
- End state: Green exact test/Plan commit. Scope limited to File 1 and the Plan.
- Test-first gate: Not applicable for a test-only verification Step. Validate the real database failure with the successful control, fail if SQL CHECK never executes or partial rows escape, and show any observed integration failure against the exact source candidate. A missing sibling class or configuration is a setup failure, separate from behavioral proof.
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`

- Purpose: Verify real command, repository, Outbox and lease through the local PostgreSQL boundary.
- Symbols: DdcTenantIngressWorkflowPersistenceIT uses the existing DdcTenantIngressPublicationService, DdcTenantIngressDeliveryHandler, DdcConfigService, DdcTenantIngressLeaseService and TransactionalOutbox.
- Repository evidence: DdcConfigDeliveryPersistenceIT has actual Egon MP/PostgreSQL/Outbox managed setup and SQL constraint injection. DdcTenantIngressManagementPersistenceTest proves direct management repository scopes and fences.
- Dependencies and consumers: §4.6 and §6. Parent cites exact test results as T08 evidence.
- Why now: Verify integration after the production boundary candidates are available and before the parent final Phase 3 audit.
- Contract/signature changes: Existing production API signatures. New JUnit test fixture only.
- Input/output and state mapping: Existing protected config document, desired/task state and frozen Outbox envelope. Fixture maps stored payload and metadata to DeliveryContext and real managed rows to immutable comparison facts.
- Error and edge behavior: Guard against non-loopback or standby environment. Real SQL constraint failure, no owner calls on omitted input, retained receipts, disable fence and stale attempt/head checks.
- Required change: Implement TEST-001 to TEST-006 using only the exact test owner paths. Keep temporary credentials and data local and suppress background polling while exercising real enqueue.
- Standards impact: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001 and §4.8.
- Literal rule enforcement: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10 and Rule 11.
- Verification contribution: Exact disjoint side-effect boundaries and current authoritative facts independently checked through physical JDBC.
- After this file: Parent has isolated proof evidence and any real related code defects for the appropriate owner.

- Validation working directory: A disposable Tianshu archive containing the recorded candidate revision and scoped dependent source files.
- Verification command: mvn -B -o -Dmaven.repo.local=/Users/mario/maven/repository -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressWorkflowPersistenceIT -Dsurefire.failIfNoSpecifiedTests=false test
- Expected result: Every selected case runs with zero skips, errors or failures on the dedicated loopback PG.
- Failure returns to: Fix test defects in the fixture. Send confirmed production regressions to the responsible service owner with test assertions preserved.
- Completion criteria: Actual managed Outbox and same-PRIMARY transaction exercised. Successful state, consistency edge, negative paths and precise scope verified.
- Rollback: Revert the test-only local commit. Shut down the isolated PG process and remove only task-owned scratch paths.
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`, `docs/egon/plan/2026-12-02-02-58-tenant-ingress-phase3-t08-persistence.md`
- Commit: test(ingress): verify tenant ingress workflow on PostgreSQL

## 8. Test, Validation, and Quality Gates

| Test | Observable proof |
| --- | --- |
| TEST-001 | Publish a first document and capture physical config/version/intent/desired/step/task/snapshot/outbox rows and observed owner calls. Omit one known code while leaving another entry, expect exact 409, compare prior full footprint. Reject a caller without the dedicated capability on the same protected writer. |
| TEST-002 | Reject the second sorted app-binding destination through a real check constraint on the physical Outbox table. Assert the safe 503 plus the PostgreSQL sequence witness after both CHECK evaluations, and compare the full published footprint including the preceding event, audit, config pointers and task. Drop constraint and rerun the same command to verify normal physical business/Outbox rows and matching event identifiers. |
| TEST-003 | Establish actual owned PREPARED material before the fixture marks that historical snapshot SERVING. Explicit disable increases persisted fence, prevents old R in real lease read, preserves identity and writes no remote deletion. Invoke actual DdcConfigService rollback to a historical config version. Assert draft-only behavior and separately publish it at a higher accepted R. Exercise a global foreign reservation at the writer using a separate owner and environment seeded through the actual repository. |
| TEST-004 | Accept two codes, produce one late owner failure after earlier success, and resume the same task through actual retry. Preserve permanent successful receipts/type and prior real ID. Before and after retry assert FAILED or PUBLISHING/PREPARED progress, never early SUCCESS. Reject a retry Outbox insert and check entire old attempt and step footprint survives. Compare the committed new attempt and stale prior event behavior. Deliver the healthy code before the previously failed code. |
| TEST-005 | Accept origin R, supersede before original IDENTITY is attached, deliver old work and current work in controlled order and prove current uses the frozen original command for recovery. Keep an owner call in flight while higher R wins, then release it and verify stale callback cannot seal or advance current material. Use actual stored Outbox events and authoritative head/attempt rows. |
| TEST-006 | Reject only the deterministic prepared Outbox insert in PostgreSQL. Require the actual delivery handler to return technical retry and verify zero material and READY writes while successful earlier remote receipts remain durable. Remove the constraint, redeliver the stored event, and verify exactly one persisted prepared hint and replay deduplication. |

Resolve actual table/column identity from managed SQL. Verify physical-only setup in a parallel independent connection, stable canonical event and material payloads. Run strict Plan validator and exact two-file scope diff after focused PG. Record local fixture version, command results and scratch disposition.

## 9. Migration, Compatibility, Rollout, and Rollback

Reuse prior managed migration manifests at their approved revisions. Test only. The PostgreSQL CHECK and sequence witnesses exist solely in the disposable database during TEST-002, TEST-004 and TEST-006. The test removes them in finally before fulfilling the positive control. Technical worker scheduled dispatch, Phase 4 K8s, real rollout/ACK, live identity Service credentials and production acceptance remain outside this fixture.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Step | Evidence |
| --- | --- | --- |
| PLAN-REQ-001 | Step 1 | TEST-001, TEST-003 |
| PLAN-REQ-002 | Step 1 | TEST-002, TEST-006 |
| PLAN-REQ-003 | Step 1 | TEST-003 |
| PLAN-REQ-004 | Step 1 | TEST-004, TEST-005 |

## 11. Risks, Blockers, and User Decisions

Production workflow is owned and implemented concurrently. Known unstaged APIs are inputs to integration. A failing runtime path will be reported to its owner with actual evidence, keeping the integration test's assertions. Actual local deployment is never inferred from test startup. A TEST-003 prior SERVING state is a local seeded starting condition representing already active service. The test verifies real disable authority without attempting Phase 4 promotion.

## 12. Review and Acceptance

Request parent design approval before writing the test. Verify independently actionable evidence for every gate. Execute only once Step 1 is approved and owner APIs can be wired. Final audit appended to this Plan after candidate tests.

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | §§2, 4.7, 6–8 | Dedicated tests invoke host Services through Spring and observe the existing traditional MP/SQL boundaries. | Recheck exact candidate |
| MC-REUSE-001 | Applicable | PASS | §§2, 4.7, 6–8 | Reuse native isolated fixture pattern, managed runner, Outbox auto-configuration and exact tenant ingress production beans. | Recheck exact candidate |
| MC-DEP-001 | Applicable | PASS | §§2, 4.7, 6–8 | No dependencies, POM, managed scripts or runtime fixtures added. | Recheck exact candidate |
| MC-NAME-001 | Applicable | PASS | §§2, 4.7, 6–8 | WorkflowPersistenceIT and semantic case names locate physical persistence proof. | Recheck exact candidate |
| MC-VALID-001 | Applicable | PASS | §§2, 4.7, 6–8 | Exact loopback admin URL, fresh UUID database, actual PRIMARY proof and fixed scope authorization. Deliberate physical CHECK failure checked. | Recheck exact candidate |
| MC-MODEL-001 | Applicable | PASS | §§2, 4.7, 6–8 | Reuse existing immutable Event, owner command/receipts and typed DTOs. The fixture captures immutable physical row facts. | Recheck exact candidate |
| MC-CONVERT-001 | Applicable | PASS | §§2, 4.7, 6–8 | Reuse actual repository converters and canonical codecs. The test reads persisted envelope and constructs the existing DeliveryContext. | Recheck exact candidate |
| MC-LOG-001 | Applicable | PASS | §§2, 4.7, 6–8 | Keep fixture credentials out of plan/logging, isolate generated YAML with owner-only permissions. | Recheck exact candidate |
| MC-BEAN-001 | Applicable | PASS | §§2, 4.7, 6–8 | Use actual qualified transaction manager, MyBatis and Outbox beans and explicit fixture components with scope-compatible names. | Recheck exact candidate |
| MC-UTIL-001 | Applicable | PASS | §§2, 4.7, 6–8 | Use JdbcTemplate, ApplicationContextRunner, JUnit, bounded JDK latches, no new container harness. | Recheck exact candidate |
| MC-JSON-001 | Applicable | PASS | §§2, 4.7, 6–8 | Read physical payload/headers via Jackson and reuse canonical material and receipt codec for the existing wire schema. | Recheck exact candidate |
| MC-TIME-001 | Applicable | PASS | §§2, 4.7, 6–8 | Stored occurredAt tested as UTC Instant with fixed test clock and bounded monotonic waits. | Recheck exact candidate |
| MC-CONFIG-001 | Applicable | PASS | §§2, 4.7, 6–8 | Temporary wired loopback config, explicit test opt-in, poller and cleanup disabled only for deterministic invocation. | Recheck exact candidate |
| MC-PATTERN-001 | Applicable | PASS | §§2, 4.7, 6–8 | Observe real enqueue and exact DeliveryHandler adapter, no replacement Store or business state machine. | Recheck exact candidate |
| MC-SCOPE-001 | Applicable | PASS | §§2, 4.7, 6–8 | Exactly one durable test file and this Plan. No physical endpoint beyond new test database on isolated cluster. | Recheck exact candidate |
| MC-TEST-001 | Applicable | PASS | §§2, 4.7, 6–8 | Positive and failure witnesses on actual PostgreSQL, with no skipped tests in acceptance run. | Recheck exact candidate |
| MC-BLOCKER-001 | Applicable | PASS | §§2, 4.7, 6–8 | After parent review, production APIs, all individual checks and exact candidate tested must converge before commit. | Recheck exact candidate |

PASS — Ready for user review

## 13. Step 1 Execution and Final Audit

PostgreSQL 18.3 on 127.0.0.1 ran all scenarios against fresh randomly named databases and applied the application's managed migration CLI before each case. The application context used the named production repositories, mapper, transaction manager, Admin dispatcher restriction, producer, worker handler, and lease authority. The fixed application clock controlled event timestamps. The only external authority substitution was the typed holder/sword port fixture.

Real PostgreSQL rejected the original acceptance at historical `ck_config_version_manifest_shape` because the config-version field required a text version. The owner fix `af84458978745b3b7157f73c27eaaec252eee05b` preserves the numeric authoritative desired envelope and writes the expected text version in generic history. A deterministic integration RED then exposed processing order that skipped an old failed code after a successful sibling was delivered first. The writer fix `af0bb42` resets only failed steps in the new attempt transaction. The acceptance check continues comparing all stable physical rows.

The focused final run used the Step 1 Maven command and opt-in settings described in §6 on a fresh archive of worker commit `4a13e4a09bc88dfa615cf6133ba3feef5c6a5099`, including the committed orchestration `38b4103`, and overlaid only the new test file. It completed seven tests with zero failures, errors or skips. `/tmp/tianshu-t08-second.log` records the manifest failure, `/tmp/tianshu-t08-retry-order-red.log` records the one remaining ordering failure after deterministic Admin wiring, and `/tmp/tianshu-t08-green.log` records the first passing PostgreSQL run. The exact committed-head rerun is in `/tmp/tianshu-t08-committed-head.log`. The database server proof log `/tmp/tianshu-t08-postgresql-proof.log` records the rejected acceptance, retry and READY events. Coverage includes source-only Phase 3 behavior. Phase 4 promotion, K8s, ACK, technical worker polling and live owner service credentials were outside the authorized run.

### 13.1 Manual Checks on the exact test

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Workflow fixture starts actual publication, management, handler and lease beans | Traditional application layer and PostgreSQL exercised | None |
| MC-REUSE-001 | Applicable | PASS | Production managed CLI, actual MP, Outbox auto-configuration, dedicated access policy | No replacement persistence or business implementation | None |
| MC-DEP-001 | Applicable | PASS | Exact two-file commit scope | No new dependencies, schema, client or runtime configuration | None |
| MC-NAME-001 | Applicable | PASS | WorkflowPersistenceIT and all seven semantic scenario names | Evidence maps to real outcomes | None |
| MC-VALID-001 | Applicable | PASS | Reserved-role rejection, foreign ownership conflict, fixed PRIMARY loopback, expected 503 and sequence witnesses | SQL and authorization constraints exercised | None |
| MC-MODEL-001 | Applicable | PASS | Fixed existing DTOs and typed owner port, immutable fixture records | Commands, receipts and material retain their actual shapes | None |
| MC-CONVERT-001 | Applicable | PASS | Managed repository converters and actual Outbox JSON read by DeliveryContext | No modified production conversion boundary | None |
| MC-LOG-001 | Applicable | PASS | Owner-only scratch target file with cleanup, existing real operation-log enqueue | Audit rows participate in rollback using fixture credentials | None |
| MC-BEAN-001 | Applicable | PASS | Spring context actual qualified transaction and repository beans | Admin dispatch scope and typed authority substitution explicit | None |
| MC-UTIL-001 | Applicable | PASS | JUnit, JdbcTemplate, PGSimpleDataSource, OpenJDK latches and executor | Existing toolchain and synchronization | None |
| MC-JSON-001 | Applicable | PASS | PostgreSQL jsonb_typeof, exact event equality and canonical codec | Generic history string and numeric desired verified separately | None |
| MC-TIME-001 | Applicable | PASS | Fixed UTC event times and bounded latch route | Deterministic stale callback without guessed sleeps | None |
| MC-CONFIG-001 | Applicable | PASS | Opt-in guarded local PRIMARY, fresh DB and actual Admin dispatch restriction | Default suite makes no external database connection | None |
| MC-PATTERN-001 | Applicable | PASS | Actual TransactionalOutbox, physical constraint, real handler | Producer and consumer boundaries exercised independently | None |
| MC-SCOPE-001 | Applicable | PASS | Exact §5 paths and sibling corrective commits | No owner production file or shared runtime mutation by this Step | None |
| MC-TEST-001 | Applicable | PASS | JDBC error witnesses plus 7/7 real PostgreSQL suite | Happy, high-risk failure and transaction consistency all executed | None |
| MC-BLOCKER-001 | Applicable | PASS | Earlier two behavioral blocks resolved and all checks passed | No unresolved Step-local failure | None |

### 13.2 Literal rules on the exact test

| Rule | Applicability | Status | Diff evidence | Validation evidence | Finding | Action |
| --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | Applicable | PASS | Named fixture roles and end-to-end methods | Exact seven test cases | Domain-level naming preserved | None |
| Rule 2 | Applicable | PASS | Actual principal, owner policy, DB safety validation | Scope, omission, and global uniqueness cases | Scope and safe SQL boundaries hold | None |
| Rule 3 | Applicable | PASS | Immutable fixture facts and actual typed BO, Event, DTO | Replay and changed attempt assertions | No general data shape added | None |
| Rule 4 | Applicable | PASS | Qualified fixture application and actual named beans | Actual Spring MP and Outbox assembly | No cross-tenant bypass | None |
| Rule 5 | Applicable | PASS | Existing JDK, managed runner, Spring and JUnit | Offline reactor executes | No added dependency or external schema | None |
| Rule 6 | Applicable | PASS | Jackson and common canonical codec | JDBC event/manifest and receipt shape asserts | Existing wire types preserved | None |
| Rule 7 | Applicable | PASS | Guarded PG opt-in with test-only metadata | Disposable PRIMARY run | No auto-connected external infrastructure | None |
| Rule 9 | Applicable | PASS | Actual producer and delivery handler, explicit DB witnesses | Three physical Outbox failure scenarios | Existing CQE lifecycle and safety boundaries exercised | None |
| Rule 10 | Applicable | PASS | java.time Clock and bounded j.u.c wait | Exact UTC event and controlled interleaving | Time policy unchanged | None |
| Rule 11 | Applicable | PASS | Traditional Admin persistence integration test | Strict Plan and exact two-path scope | No application architecture change | None |
