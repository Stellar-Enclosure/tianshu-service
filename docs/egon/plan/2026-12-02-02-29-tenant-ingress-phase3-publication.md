# Phase 3 tenant-ingress draft and publication acceptance

| Field | Value |
| --- | --- |
| Document | 2026-12-02-02-29-tenant-ingress-phase3-publication.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 02:29 PST |
| Updated | 2026-12-02 03:06 PST |
| Owner | Tianshu Admin publication implementation |
| Repository | tianshu-service |
| Scope | Reserved YAML draft, atomic accepted desired and current FAILED retry |
| Source Requirement | Authorized Phase 3 publication task and contract §4.2, §5, §5.1 and §7 T08 |
| Baseline Revision | dev at 6bd91ea899be06cf937f417823865612ddd8281f |
| Implements Spec | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9 and authorized Phase 3, source blob 62382eae2cf477a1224252ca670cc22f464f0ccb |
| Effective Specs | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [Controlled scope](2026-12-02-01-52-tenant-ingress-phase3-scope.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | None |

## 1. Summary

Add protected YAML draft operations and one atomic desired acceptance and explicit retry path using the existing DTOs and physical PRIMARY Transactional Outbox.

## 2. Target Spec and Effective Design

### 2.1 Primary target

[Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) §4.2, §5, §5.1 and §7 T08.

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | Approved Phase 3 at source blob above | §4.2, §5, §5.1 and §7 T08 | Defines controlled scope, immutable accepted input and event/retry boundaries |

### 2.3 Superseded or excluded content

Sibling Steps own strict intake, storage, owner client, worker delivery, task projection and runtime sealing. Phase 4 readiness and deployment remain outside this Step.

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5 | Protected YAML draft services retain existing DTOs | Dedicated preview, validation and draft-only rollback | Existing configuration service and bootstrap |
| PLAN-REQ-002 | §5 and §5.1 | Preserve all last accepted codes and immutable persistent origin facts | Omission and identity/host conflicts fail before side effects | Publication preflight and draft checks |
| PLAN-REQ-003 | §4.2 and §5.1 | Publish desired, task and events atomically | One physical PRIMARY transaction holds revisions, fences, task, accepted audit and per-code events | Publication service and event |
| PLAN-REQ-004 | §4.2 and §5.1 | Retry only current failed accepted revision | Same immutable R, distinct next attempt events and no native dispatch | Publication service and dispatcher |
| PLAN-REQ-005 | §5 and §7 T08 | Verify owner and dedicated access on each operation | WRITE-only bootstrap and PUBLISH-only acceptance, retry and replay enforcement | Existing scope access and new command services |

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

Reproduce native ingress task misrouting, then add the immutable event, scope initializer and publication service. Wire existing config and publish paths, adjust affected manual constructions and run focused regressions in a scratch copy.

### 4.2 Test-first strategy

Call the current native task discriminator with valid Platform ingress evidence in a baseline archive. Confirm the assertion fails before production changes. Add bound field, rejection, clock, sequence and retry checks as the new contracts become callable. Parent owns physical PRIMARY and Outbox rollback verification in disposable PostgreSQL T08.

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | Scope Step and sibling parser, management repository, owner client and command factory | Independently owned storage, intake and owner work | Parent edits in config and publish service or shared build targets | Direct existing callers and exact compile candidate |

### 4.4 Commit boundaries

Commit the coherent reserved workflow as one explicit, repository-local Step.

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| Bootstrap and draft | Required §5 | Existing metadata and config repository owners, generic workload policies | Direct branch and existing write repositories | Existing DTOs and transaction | Implement |
| Accepted revision | Required §5.1 | ddcPublishTransactionTemplate locks config and existing Outbox enqueues synchronously | Use same physical transaction and existing audit | One command service | Implement |
| Retry and event | Required §4.2 and §5.1 | DdcPendingPublishDispatcher handles workload task evidence | Explicit discriminator and event record | No new broker or API | Implement |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| Bootstrap and draft | PLAN-REQ-001, PLAN-REQ-005 | Native policy used by baseline preview | Scope policy, parser and existing metadata services | Protected metadata and draft | Existing configuration operations | Step 1 |
| Accepted and retry | PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Native dispatcher misroutes platform evidence | Management repository, command factory, read-only owner client, publish transaction and Outbox | Immutable desired head and events | Parent worker | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| Architecture | Existing Admin services and repository/Egon Mapper interfaces | §5.1 existing DTOs | Reuse owning methods and add a dedicated command service | Step 1, MC-ARCH-001 |
| Injection and validation | Existing named service, ObjectProvider options and Jakarta types | §5 and §5.1 | Constructor injection, strict parser and scoped operations | Step 1, MC-BEAN-001 and MC-VALID-001 |
| JSON and times | Jackson, canonical JSON and legacy UTC tasks | §4.2 | Immutable event record and explicit UTC clocks | Step 1, MC-JSON-001 and MC-TIME-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| Scope and DTOs | Existing policy and config/publish interfaces | DdcTenantIngressAccessPolicy and existing service DTOs | Same access and request contract | Reuse | None | Step 1, MC-REUSE-001 |
| Primary writes and hint | Existing native publisher, dispatcher and Egon TransactionalOutbox | ddcPublishTransactionTemplate and enqueueNative | Can reuse physical transaction and technical lifecycle | Reuse | Dedicated event and service | Step 1, MC-DEP-001 |
| Accepted audit | Existing DdcPublishService and OperationLogRecorder | Native recordAccepted writes in publish transaction | Same existing action and audit flow | Reuse | Invocation only | Step 1, MC-LOG-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §4.2, §5, §5.1 | Use exact named Event and Service files in §7. | §7 ordered paths | Use exact named Event and Service files in §7. | MC-NAME-001 | Step 1 | PASS |
| Rule 2 | §4.2, §5, §5.1 | Use existing Jakarta CQE input and strict schema; enforce domain and identity invariants in owning services. | §7 ordered paths | Use existing Jakarta CQE input and strict schema; enforce domain and identity invariants in owning services. | MC-VALID-001 | Step 1 | PASS |
| Rule 3 | §4.2, §5, §5.1 | Use immutable event record and existing BOs/DTOs. | §7 ordered paths | Use immutable event record and existing BOs/DTOs. | MC-MODEL-001 | Step 1 | PASS |
| Rule 4 | §4.2, §5, §5.1 | Use explicit stable bean names, final injected collaborators and existing qualified transaction and clock. | §7 ordered paths | Use explicit stable bean names, final injected collaborators and existing qualified transaction and clock. | MC-BEAN-001 | Step 1 | PASS |
| Rule 5 | §4.2, §5, §5.1 | Use JDK, Jackson, Spring TX and current Egon APIs. | §7 ordered paths | Use JDK, Jackson, Spring TX and current Egon APIs. | MC-UTIL-001 | Step 1 | PASS |
| Rule 6 | §4.2, §5, §5.1 | Frozen six-field event and canonical draft and desired envelopes. | §7 ordered paths | Frozen six-field event and canonical draft and desired envelopes. | MC-JSON-001 | Step 1 | PASS |
| Rule 7 | §4.2, §5, §5.1 | Use existing timeout property and parameterized control owner. | §7 ordered paths | Use existing timeout property and parameterized control owner. | MC-CONFIG-001 | Step 1 | PASS |
| Rule 9 | §4.2, §5, §5.1 | Use direct service dispatch and existing Outbox. | §7 ordered paths | Use direct service dispatch and existing Outbox. | MC-PATTERN-001 | Step 1 | PASS |
| Rule 10 | §4.2, §5, §5.1 | Verify UTC Z event and existing legacy UTC row timestamps. | §7 ordered paths | Verify UTC Z event and existing legacy UTC row timestamps. | MC-TIME-001 | Step 1 | PASS |
| Rule 11 | §4.2, §5, §5.1 | Retain existing Admin Controller, Service, Repository and Egon Mapper ownership. | §7 ordered paths | Retain existing Admin Controller, Service, Repository and Egon Mapper ownership. | MC-ARCH-001 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Required

| Time ID | Fields/symbols | Semantics | Java/runtime type | Storage policy | Wire policy | Business zone source | Display zone source | Boundary / DST rules | Precision / Clock | Compatibility | Verification |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TIME-001 | DdcTenantIngressChangedEvent.occurredAt | Occurred instant | Instant | UTC instant | UTC Z | Not applicable: absolute instant | Not applicable: machine hint | UTC instant avoids gaps and overlap | ddcPublishClock and ISO 8601 precision | Frozen event schema | Step 1, TEST-001 fixed clock JSON |
| TIME-002 | DdcConfigVersionBO.createdAt, DdcPublishTaskBO timestamps and metadata bootstrap createdAt/updatedAt | Occurred instant | Instant and LocalDateTime | Legacy UTC | Internal | UTC via ZoneOffset.UTC | Not applicable: existing task DTO | Convert with explicit UTC excluding host zone | ddcPublishClock and existing SQL precision | Legacy UTC interpretation and conversion use LocalDateTime.ofInstant with ZoneOffset.UTC | Step 1, TEST-002 version and task timestamps |

## 5. Change File Tree

- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/event/DdcTenantIngressChangedEvent.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressScopeInitializer.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPendingPublishDispatcher.java`
- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressScopeInitializerTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeIsolationTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishPreparationTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcConfigDeliveryPersistenceIT.java`
- MODIFY `docs/egon/plan/2026-12-02-02-29-tenant-ingress-phase3-publication.md`

- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcNativeConfigRolloutServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcNativeConfigRolloutService.java`

- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressAcceptedMaterialReader.java`

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

Archive dev 6bd91ea for baseline RED. Overlay only verified sibling dependency sources and owned files for GREEN. Keep shared target directories untouched.

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| Toolchain | mvn -v | Java 25 and Maven 3.9.14 | Isolated local tests |
| Dependencies | mvn -o | Existing resolved dependencies and user-approved intake artifact owned by sibling | No new dependency here |
| Runtime | Parent T08 disposable PostgreSQL | Separate accepted primary/outbox transaction fixture | No shared environment |

### 6.3 Immutable constraints and approved decisions

1. Protect the canonical scope and YAML with the actual owner capability. Dedicated preview and freeze use accepted state and the existing DTO. Write a fixed namespace draft envelope, and keep published pointer and fences during rollback. On initial create, bootstrap only app, namespace and binding and require preexisting ACTIVE xingyuan/test.
2. Preflight compares the latest accepted published pointer and permanent origins. Preserve all old codes including pending and disabled; reject immutable host/authHost, owner mode, original admin subject and adopted identity changes. Reject disabled first create. Verify new adopt even when disabled. When enabled prior create has no attached identity, validate its exact original frozen command. Worker rechecks current associated command after origin. Skip old disabled external reads and never create unused identity.
3. Perform read-only owner validation outside any SQL transaction. Then one physical PRIMARY write transaction locks config first, intents second and rechecks expected draft version, accepted head and ownership. Store the exact origin command plus digest. Advance fences for disable, reenable and app removal, including removal when already disabled. Count post-fence active snapshots plus newly enabled entries against 1000. Never delete identities, clients or legacy SERVICE.
4. Before advancing published pointer, supersede old PUBLISHING/FAILED accepted head and task. Persist config, version R, accepted immutable SHA-256 material, PUBLISHING ASYNC task, accepted audit and one exact frozen event per code, including disabled, via synchronous existing Outbox. Initial accepted evidence kind TENANT_INGRESS and phase PROVISIONING with zero ACK. Event header tenantId comes from mapped control DATA tenant.
5. Retry only current FAILED accepted desired/task, locking config then task and checking scope, kind, R and attempt. Advance attempt, reset desired/task to PUBLISHING and enqueue fresh per-code events in the same transaction. Keep original revision, body and successful step receipts. Exact uncertain-commit recovery checks still-current head, shape/digest, timeout and attempt after authorization. Normal business errors stay visible.
6. No existing native path processes this scope, including malformed evidence. Optional new bean lookup only preserves isolated native test assemblies; authorized reserved calls fail closed when the bean is absent.

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | Deterministic event ID from owner, change, attempt and code | Existing Outbox message ID and dedupe key | Retry emits distinct events and replay dedupes | Assert per-code and attempt identity |
| PLAN-CLAR-002 | Compare timeout and body on replay | DdcPublishRequest and current native behavior | Original UI DTO and command identity | Mismatches return conflict |
| PLAN-CLAR-003 | Bootstrap only enumerated missing rows | Existing mapped repositories | Keeps ordinary metadata guards | Reject disabled or inconsistent existing metadata |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Deliver reserved draft and desired publication acceptance

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005
- Dependencies: Scope commit and sibling schema, management persistence and owner interfaces
- Baseline state: Protected scope at 6bd91ea
- Observable outcome: Dedicated draft, accepted immutable head and explicit retry
- End state: Parent worker consumes frozen per-code events
- Test-first gate: Required — native evidence predicate misroutes reserved tasks on baseline
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`

- Purpose: Reproduce baseline native dispatch of ingress evidence and add focused acceptance, preflight, retry, replay, UTC event and state conflict checks.
- Symbols: DdcTenantIngressPublicationServiceTest.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Reproduce baseline native dispatch of ingress evidence and add focused acceptance, preflight, retry, replay, UTC event and state conflict checks.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Reproduce baseline native dispatch of ingress evidence and add focused acceptance, preflight, retry, replay, UTC event and state conflict checks.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 2 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/event/DdcTenantIngressChangedEvent.java`

- Purpose: Define exactly six immutable fields, Jakarta identity, schema, environment, code, BIGINT revision and instant constraints, UTC Z occurredAt and public static eventId(long ownerDataTenantId, String changeId, int attempt, String code).
- Symbols: DdcTenantIngressChangedEvent.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Define exactly six immutable fields, Jakarta identity, schema, environment, code, BIGINT revision and instant constraints, UTC Z occurredAt and public static eventId(long ownerDataTenantId, String changeId, int attempt, String code).
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Define exactly six immutable fields, Jakarta identity, schema, environment, code, BIGINT revision and instant constraints, UTC Z occurredAt and public static eventId(long ownerDataTenantId, String changeId, int attempt, String code).
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 3 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressScopeInitializer.java`

- Purpose: Implement initialize() under verified owner WRITE and mandatory writable transaction. Require ACTIVE xingyuan/test and create or verify the existing app, namespace and binding.
- Symbols: DdcTenantIngressScopeInitializer.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Implement initialize() under verified owner WRITE and mandatory writable transaction. Require ACTIVE xingyuan/test and create or verify the existing app, namespace and binding.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Implement initialize() under verified owner WRITE and mandatory writable transaction. Require ACTIVE xingyuan/test and create or verify the existing app, namespace and binding.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 4 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`

- Purpose: Implement validateDraft, freezeDraft, preview, publish, retry and isTenantIngress. Validate accepted ownership, freeze input and atomically apply desired/task/outbox.
- Symbols: DdcTenantIngressPublicationService.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Implement validateDraft, freezeDraft, preview, publish, retry and isTenantIngress. Validate accepted ownership, freeze input and atomically apply desired/task/outbox.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Implement validateDraft, freezeDraft, preview, publish, retry and isTenantIngress. Validate accepted ownership, freeze input and atomically apply desired/task/outbox.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 5 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigService.java`

- Purpose: Dispatch protected create/upsert/update/preview/rollback to reserved validation and manifests before native YAML policy. Initialize metadata on first create and keep rollback draft-only.
- Symbols: DdcConfigService.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Dispatch protected create/upsert/update/preview/rollback to reserved validation and manifests before native YAML policy. Initialize metadata on first create and keep rollback draft-only.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Dispatch protected create/upsert/update/preview/rollback to reserved validation and manifests before native YAML policy. Initialize metadata on first create and keep rollback draft-only.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 6 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishService.java`

- Purpose: Dispatch authorized protected publish and retry to the dedicated service. Preserve publishById hydration, ordinary replay, audit and normal native flow.
- Symbols: DdcPublishService.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Dispatch authorized protected publish and retry to the dedicated service. Preserve publishById hydration, ordinary replay, audit and normal native flow.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Dispatch authorized protected publish and retry to the dedicated service. Preserve publishById hydration, ordinary replay, audit and normal native flow.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 7 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPendingPublishDispatcher.java`

- Purpose: Reject canonical reserved tuple or explicit TENANT_INGRESS kind before ordinary schemaVersion/targets qualification.
- Symbols: DdcPendingPublishDispatcher.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Reject canonical reserved tuple or explicit TENANT_INGRESS kind before ordinary schemaVersion/targets qualification.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Reject canonical reserved tuple or explicit TENANT_INGRESS kind before ordinary schemaVersion/targets qualification.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 8 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressScopeInitializerTest.java`

- Purpose: Verify exact bootstrap keys, active business and environment, existing fixed metadata and rejection of invalid existing rows.
- Symbols: DdcTenantIngressScopeInitializerTest.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Verify exact bootstrap keys, active business and environment, existing fixed metadata and rejection of invalid existing rows.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Verify exact bootstrap keys, active business and environment, existing fixed metadata and rejection of invalid existing rows.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 9 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeIsolationTest.java`

- Purpose: Use actual RBAC scope policy and exercise protected publishById, preview routing, draft-only rollback and authorization before bean lookup.
- Symbols: DdcTenantIngressScopeIsolationTest.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Use actual RBAC scope policy and exercise protected publishById, preview routing, draft-only rollback and authorization before bean lookup.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Use actual RBAC scope policy and exercise protected publishById, preview routing, draft-only rollback and authorization before bean lookup.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 10 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigServiceTest.java`

- Purpose: Adapt explicit construction and preserve normal preview, version and rollback coverage.
- Symbols: DdcConfigServiceTest.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Adapt explicit construction and preserve normal preview, version and rollback coverage.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Adapt explicit construction and preserve normal preview, version and rollback coverage.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 11 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishPreparationTest.java`

- Purpose: Adapt explicit construction and preserve normal native preparation, replay and dispatch coverage.
- Symbols: DdcPublishPreparationTest.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Adapt explicit construction and preserve normal native preparation, replay and dispatch coverage.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Adapt explicit construction and preserve normal native preparation, replay and dispatch coverage.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 12 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcConfigDeliveryPersistenceIT.java`

- Purpose: Adapt explicit construction in the existing native PRIMARY / Outbox integration fixture.
- Symbols: DdcConfigDeliveryPersistenceIT.java
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Adapt explicit construction in the existing native PRIMARY / Outbox integration fixture.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Adapt explicit construction in the existing native PRIMARY / Outbox integration fixture.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 13 — `MODIFY docs/egon/plan/2026-12-02-02-29-tenant-ingress-phase3-publication.md`

- Purpose: Record the exact Step candidate, baseline RED, focused GREEN, Manual Checks and runtime limits.
- Symbols: 2026-12-02-02-29-tenant-ingress-phase3-publication.md
- Repository evidence: The existing service and DAO or repository paths above own the corresponding request and mapped state.
- Dependencies and consumers: §4.6 and the corresponding config, task or owner port.
- Why now: After its prerequisites and before the related consumer or verification.
- Contract/signature changes: Record the exact Step candidate, baseline RED, focused GREEN, Manual Checks and runtime limits.
- Input/output and state mapping: Explicit §6.3 rules and existing DTOs.
- Error and edge behavior: Reject authority and stale state before effects; enforce atomicity for in-transaction failures.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves the established Service and Repository boundary.
- Required change: Record the exact Step candidate, baseline RED, focused GREEN, Manual Checks and runtime limits.
- Verification contribution: §8 targeted assertions and regression.
- After this file: Include the named obligation in the isolated candidate.

#### File 14 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcNativeConfigRolloutServiceTest.java`

- Purpose: Exercise the native wake-up consumer directly with reserved task scope and TENANT_INGRESS evidence. Assert exit before config, version, workload and audit calls.
- Symbols: DdcNativeConfigRolloutServiceTest.java
- Repository evidence: DdcNativeConfigRolloutService.matches independently admitted any schemaVersion 1 evidence with a targets array.
- Dependencies and consumers: Existing native Outbox ingress adapter and task reconcile path.
- Why now: The final source audit found a direct second route into native task mutations.
- Contract/signature changes: Exercise the native wake-up consumer directly with reserved task scope and TENANT_INGRESS evidence. Assert exit before config, version, workload and audit calls.
- Input/output and state mapping: Reserved and explicitly typed tenant ingress tasks are not native.
- Error and edge behavior: Exit with the existing false result for unmatched hints before downstream reads and mutation.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 uses the existing publish service layer.
- Required change: Exercise the native wake-up consumer directly with reserved task scope and TENANT_INGRESS evidence. Assert exit before config, version, workload and audit calls.
- Verification contribution: Direct RED on committed native service and GREEN together with native regressions.
- After this file: Direct native rollout and existing dispatch share a reserved scope exclusion.

#### File 15 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcNativeConfigRolloutService.java`

- Purpose: Reuse the dispatcher rich discriminator before reading config or altering any task in native reconcile. Preserve the native evidence integer schema requirement.
- Symbols: DdcNativeConfigRolloutService.java
- Repository evidence: DdcNativeConfigRolloutService.matches independently admitted any schemaVersion 1 evidence with a targets array.
- Dependencies and consumers: Existing native Outbox ingress adapter and task reconcile path.
- Why now: The final source audit found a direct second route into native task mutations.
- Contract/signature changes: Reuse the dispatcher rich discriminator before reading config or altering any task in native reconcile. Preserve the native evidence integer schema requirement.
- Input/output and state mapping: Reserved and explicitly typed tenant ingress tasks are not native.
- Error and edge behavior: Exit with the existing false result for unmatched hints before downstream reads and mutation.
- Standards impact: MC-ARCH-001, MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 uses the existing publish service layer.
- Required change: Reuse the dispatcher rich discriminator before reading config or altering any task in native reconcile. Preserve the native evidence integer schema requirement.
- Verification contribution: Direct RED on committed native service and GREEN together with native regressions.
- After this file: Direct native rollout and existing dispatch share a reserved scope exclusion.

#### File 16 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressAcceptedMaterialReader.java`

- Purpose: Decode the one immutable accepted envelope with exact shape, canonical UTF-8 and SHA-256 validation, then invoke the existing strict schema. Share the same bean with the lite worker.
- Symbols: DdcTenantIngressAcceptedMaterialReader.read(DdcTenantIngressDesiredBO)
- Repository evidence: Worker lite uses explicit imports; writer owns decoded desired history operations.
- Dependencies and consumers: Existing named material codec and strict document validator. Both publisher and delivery worker consume the decoded BO.
- Why now: Parent transferred its compile-facing source to this Step so the writer commit compiles independently.
- Contract/signature changes: Named shared component with one pure read operation.
- Input/output and state mapping: Verify exact three-field envelope, immutable full-envelope SHA-256 and canonical representation before returning validated typed document.
- Error and edge behavior: Raise fixed 503 for corrupted, noncanonical, incomplete or unknown material.
- Standards impact: MC-ARCH-001, MC-REUSE-001, MC-JSON-001 and MC-TEST-001.
- Literal rule enforcement: Rule 6 requires canonical Jackson serialization and Rule 11 preserves the existing service boundary.
- Required change: Decode the one immutable accepted envelope with exact shape, canonical UTF-8 and SHA-256 validation, then invoke the existing strict schema. Share the same bean with the lite worker.
- Verification contribution: Real decoder roundtrip and corrupt or foreign material rejection in TEST-003.
- After this file: Exact commit retains the real decoder without depending on uncommitted sibling work.

- Validation working directory: isolated Tianshu source archive
- Verification command: `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest,DdcTenantIngressScopeInitializerTest,DdcTenantIngressScopeIsolationTest,DdcConfigServiceTest,DdcPublishPreparationTest,DdcNativeConfigRolloutServiceTest,DdcPublishTaskQueryServiceTest,DdcConfigControllerTest,DdcAdminContextSmokeTest -Dsurefire.failIfNoSpecifiedTests=false test`
- Expected result: Focused tests and Admin compilation pass.
- Failure returns to: Owning file and focused test.
- Completion criteria: Verified RED/GREEN with exact scoped commit.
- Rollback: Revert Step before dependent integration.
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/event/DdcTenantIngressChangedEvent.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressScopeInitializer.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPendingPublishDispatcher.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressScopeInitializerTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeIsolationTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigServiceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishPreparationTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcConfigDeliveryPersistenceIT.java`, `docs/egon/plan/2026-12-02-02-29-tenant-ingress-phase3-publication.md`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcNativeConfigRolloutServiceTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcNativeConfigRolloutService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressAcceptedMaterialReader.java`
- Commit: feat(tianshu): accept tenant ingress desired revisions

## 8. Test, Validation, and Quality Gates

| Gate/order | Working directory | Command or method | Scope | Expected result | Failure returns to | Requirements/runtime boundary |
| --- | --- | --- | --- | --- | --- | --- |
| RED | Isolated baseline | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest#reservedIngressTaskCannotEnterNativeDispatch -Dsurefire.failIfNoSpecifiedTests=false test` | Native task discriminator | Intended assertion fails | File 7 | PLAN-REQ-004 |
| GREEN | Isolated candidate | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest,DdcTenantIngressScopeInitializerTest,DdcTenantIngressScopeIsolationTest,DdcConfigServiceTest,DdcPublishPreparationTest,DdcNativeConfigRolloutServiceTest,DdcPublishTaskQueryServiceTest,DdcConfigControllerTest,DdcAdminContextSmokeTest -Dsurefire.failIfNoSpecifiedTests=false test` | All focused and existing regression tests | Exit 0 | Owning file | All source behavior |
| TEST-001 | Isolated candidate | DdcTenantIngressPublicationServiceTest via GREEN | Exact UTC event JSON and deterministic attempt IDs | Six keys and proper Z instant | Files 2 and 4 | PLAN-REQ-003 and PLAN-REQ-004 |
| TEST-002 | Isolated candidate | DdcTenantIngressPublicationServiceTest via GREEN | Version/task timestamps and ordering | Explicit UTC and behavior preserved | Files 3, 4 and 5 | PLAN-REQ-001 and PLAN-REQ-003 |
| TEST-003 | Isolated candidate | DdcTenantIngressPublicationServiceTest via GREEN | Real material decoder and event Jakarta constraints | Reject corrupt digest, noncanonical bytes, extra fields and invalid event values | Files 1, 2 and 16 | PLAN-REQ-002, PLAN-REQ-003 and PLAN-REQ-004 |
| T08 | Parent isolated PostgreSQL | Actual PRIMARY and Transactional Outbox rollback and retry fixture | Runtime consistency | Config, accepted, task and events all atomic | Parent integration | All runtime |
| Static | Tianshu repository | `git diff --check` and path-limited commit diff | Exact paths | Exit 0 | Owning file | All static |

## 9. Migration, Compatibility, Rollout, and Rollback

Use the sibling storage migration and existing DTOs. This Step adds no migrations, deployment action or new frontend fields. Runtime verification follows in the parent PostgreSQL fixture.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5 | Step 1 | 3, 4, 5, 8, 9, 10 | GREEN | Draft, preview and rollback |
| PLAN-REQ-002 | §5 and §5.1 | Step 1 | 1, 4, 5, 9, 16 | GREEN, TEST-003 and T08 | Omission and immutable facts |
| PLAN-REQ-003 | §4.2 and §5.1 | Step 1 | 1, 2, 4 | TEST-001, TEST-002 and T08 | Atomic accepted revision and outbox |
| PLAN-REQ-004 | §4.2 and §5.1 | Step 1 | 1, 2, 4, 6, 7, 11, 12, 14, 15 | RED, GREEN and T08 | Current retry and native routing |
| PLAN-REQ-005 | §5 and §7 | Step 1 | 3, 4, 5, 6, 8, 9 | GREEN | Verified owner and capability |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | Schemas and owner adapter are independently developed | Step 1 | Shared source and sibling API messages | Siblings and parent | Isolate build and verify final same head |
| RISK-002 | Physical Outbox verification needs disposable PostgreSQL | Step 1 | Unit tests cover call order only | Parent | Complete T08 after integration |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

The existing protected scope gains the required dedicated draft and desired acceptance workflow.

### 12.2 Spec consistency

Compare accepted history and preserve origin ownership, exact event hints and current retry semantics.

### 12.3 Repository executability

Use the current source-level interfaces and isolated Maven targets.

### 12.4 Test and release completeness

The Step verifies focused logic. Parent runs physical acceptance before reporting whole Phase 3.

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Retain existing Admin Controller, Service, Repository and Egon Mapper ownership. | Reviewed at Plan level | Record execution evidence |
| MC-REUSE-001 | Applicable | PASS | Reuse existing scope policy, parser, command factory, PRIMARY transaction, audit and Outbox. | Reviewed at Plan level | Record execution evidence |
| MC-DEP-001 | Applicable | PASS | No change to Maven or generator contracts. | Reviewed at Plan level | Record execution evidence |
| MC-NAME-001 | Applicable | PASS | Use exact named Event and Service files in §7. | Reviewed at Plan level | Record execution evidence |
| MC-VALID-001 | Applicable | PASS | Use existing Jakarta CQE input and strict schema; enforce domain and identity invariants in owning services. | Reviewed at Plan level | Record execution evidence |
| MC-MODEL-001 | Applicable | PASS | Use immutable event record and existing BOs/DTOs. | Reviewed at Plan level | Record execution evidence |
| MC-CONVERT-001 | Not applicable | N/A | Keep existing MapStruct and canonical JSON boundaries. | Reviewed at Plan level | Record execution evidence |
| MC-LOG-001 | Applicable | PASS | Use existing accepted audit and avoid payload or identity in errors. | Reviewed at Plan level | Record execution evidence |
| MC-BEAN-001 | Applicable | PASS | Use explicit stable bean names, final injected collaborators and existing qualified transaction and clock. | Reviewed at Plan level | Record execution evidence |
| MC-UTIL-001 | Applicable | PASS | Use JDK, Jackson, Spring TX and current Egon APIs. | Reviewed at Plan level | Record execution evidence |
| MC-JSON-001 | Applicable | PASS | Frozen six-field event and canonical draft and desired envelopes. | Reviewed at Plan level | Record execution evidence |
| MC-TIME-001 | Applicable | PASS | Verify UTC Z event and existing legacy UTC row timestamps. | Reviewed at Plan level | Record execution evidence |
| MC-CONFIG-001 | Applicable | PASS | Use existing timeout property and parameterized control owner. | Reviewed at Plan level | Record execution evidence |
| MC-PATTERN-001 | Applicable | PASS | Use direct service dispatch and existing Outbox. | Reviewed at Plan level | Record execution evidence |
| MC-SCOPE-001 | Applicable | PASS | Only the exact Step files change. | Reviewed at Plan level | Record execution evidence |
| MC-TEST-001 | Applicable | PASS | Confirm baseline RED and focused GREEN before exact commit. | Reviewed at Plan level | Record execution evidence |
| MC-BLOCKER-001 | Applicable | PASS | Coordinate separate sibling APIs and parent runtime T08. | Reviewed at Plan level | Record execution evidence |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

Preserve current configuration, preview, publish and task CQEs. The new immutable event is an internal hint and uses the existing transport.

## Backend generation and dependency evidence

No generators, Maven dependencies, POMs or schema are owned by this Step.

## Intent-preserving planning revisions

Fix the metadata-only initializer scope, preserve disabled adopt verification and supersede unfinished old head before changing the pointer.

The parent approved adding the direct native reconcile boundary after the source audit found its independent evidence predicate. The direct regression is measured against the committed native service before applying the shared exclusion.

The parent transferred the shared accepted material reader into this Step. The event retains its fixed six wire properties and declares input validation constraints for the worker entry point.

## Publication execution evidence

### Isolated candidate

The final candidate was archived from 365bbe9 and overlaid with exactly the 16 paths in §5. This includes the shared accepted reader after the parent ownership transfer and excludes the sibling worker and T08 fixture. Local Maven used Java 25 and the existing offline artifact resolution. The copied candidate compiled Admin and starter sources and the Admin test tree.

- RED against 6bd91ea. The initial discriminator test was run using its baseline-compatible test body and failed on the intended result true for a reserved ingress task. One test, one failure, zero errors.
- RED against 6bd91ea. Direct native reconciliation read a configuration for a reserved ingress task. The required no-interaction assertion failed before the corrective gate. One test, one failure, zero errors.
- GREEN. The final exact Java candidate ran 96 tests, zero failures, zero errors and zero skips. This included 13 publication cases, three initializer cases, 19 scope cases and 11 direct native rollout cases. Existing controllers, ordinary publish/config/query behavior and the Admin smoke profile also passed.
- Consistency. Open transaction simulation observed every owner read outside the callback and Outbox enqueues inside it. Tested omitted disabled code, frozen pending create origin, changed draft head, app removal or disable fences, supersession, same-revision retry, committed replay, typed enqueue failure and draft-only rollback.
- Wire. Real Jackson and the Jakarta validator checked the six exact fields, UTC Z occurrence, distinct deterministic attempt IDs, binding shape and positive BIGINT revision. The real Draft-07 reader decoded a writer envelope and rejected a bad digest, noncanonical whitespace, extra envelope fields and extra document fields.
- Runtime. The local transaction-template tests observe order and error propagation. The physical PostgreSQL PRIMARY transaction, registry-backed Outbox insertion and rollback, actual owner integration, and complete worker assembly remain in the parent T08 evidence. The existing Outbox validates the requested channel through its registered DeliveryHandler before enqueue.

### Manual checks against the verified candidate

| Check ID | Status | Observed evidence |
| --- | --- | --- |
| MC-ARCH-001 | PASS | Existing Admin controllers and DTOs enter named command services through the existing repository and Egon Mapper layers. |
| MC-REUSE-001 | PASS | Reused protected scope policy, config/version/task/metadata repositories, parser and material codec, existing publish transaction, accepted audit and existing Outbox. |
| MC-DEP-001 | PASS | No POM, schema, dependency, plugin or environment change is staged by this Step. |
| MC-NAME-001 | PASS | Dedicated named services, event and reader match the ordered path inventory. |
| MC-VALID-001 | PASS | Existing Jakarta request boundaries and strict schema remain. Event and history tests check shape, authorization, origin state, admission and replay. |
| MC-MODEL-001 | PASS | Immutable event and bounded command records preserve existing CQEs, VOs and business model conversion. |
| MC-CONVERT-001 | N/A | No business converter changed. Existing versions and tasks use established MapStruct conversion. |
| MC-LOG-001 | PASS | Existing accepted audit writes via the transaction hook with safe fixed details. Exceptions expose typed codes and logs omit document and identity values. |
| MC-BEAN-001 | PASS | Named components, constructor injection, existing clock/transaction qualifiers and optional late-bound ingress port preserve regular assembly. |
| MC-UTIL-001 | PASS | Used JDK, Jackson, Spring, Egon transactional boundaries and current schema/codec APIs. |
| MC-JSON-001 | PASS | Exact event and material shape, deterministic digest, live schema decode and corrupt-input rejection were exercised. Existing API JSON contract is retained. |
| MC-TIME-001 | PASS | Fixed clock proves UTC event serialization and explicit legacy UTC version, task and binding timestamps. |
| MC-CONFIG-001 | PASS | Existing timeout properties and parameterized control scope reused. No setup literals for tenant ID, secrets or owner network destinations. |
| MC-PATTERN-001 | PASS | Dedicated direct command route with synchronous transactional enqueue and separate immutable reader. Native dispatcher and reconciler enforce the same exclusion. |
| MC-SCOPE-001 | PASS | This Step is the exact 16 paths in §5 and preserves parallel worker and T08 source. |
| MC-TEST-001 | PASS | Two isolated baseline regressions, 96 final green tests and strict Plan validation. |
| MC-BLOCKER-001 | PASS | The exact candidate compiles with the shared reader. The separate physical PostgreSQL and owner/worker acceptance is tracked by the parent. |

### Literal-rule review

| Rule | Status | Observed evidence |
| --- | --- | --- |
| Rule 1 | PASS | Names and positions match the Admin service, model/event and test owners in §7. |
| Rule 2 | PASS | Scope authority and durable state checks complement the schema and event Jakarta constraints. |
| Rule 3 | PASS | Event and new internal fixed tuples are records. Existing UI contracts compiled and passed. |
| Rule 4 | PASS | Fixed component names, final injectable dependencies and existing qualifiers. |
| Rule 5 | PASS | Existing canonical and transaction capabilities reused without new utility dependencies. |
| Rule 6 | PASS | Real Jackson encodes exact UTC event shape. The immutable material reader checks full canonical SHA-256 and strict schema. |
| Rule 7 | PASS | Existing typed timeout and owner configuration. Verified actor is the recorded operator on protected publication. |
| Rule 9 | PASS | Direct protected branch, existing transactional Outbox, no native representation for protected data. |
| Rule 10 | PASS | java.time and explicit UTC for event, legacy row writes and metadata bootstrap. |
| Rule 11 | PASS | Existing traditional service and Egon repository layout. No new runtime transport infrastructure. |
