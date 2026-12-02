# Phase 3 configuration version manifest compatibility

| Field | Value |
| --- | --- |
| Document | 2026-12-02-03-08-tenant-ingress-phase3-version-manifest.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 03:08 PST |
| Updated | 2026-12-02 03:09 PST |
| Owner | Tianshu publication implementation |
| Repository | tianshu-service |
| Scope | Historical config version manifest shape for reserved draft and publish |
| Source Requirement | Phase 3 publication compatibility and observed disposable PostgreSQL T08 failure |
| Baseline Revision | ac67cc39338c4e0e5ef6a347ed7e44d9b37fc35e |
| Implements Spec | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9 and authorized Phase 3, source blob 62382eae2cf477a1224252ca670cc22f464f0ccb |
| Effective Specs | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | [Publication acceptance](2026-12-02-02-29-tenant-ingress-phase3-publication.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | None |

## 1. Summary

Match the existing configuration history database shape for reserved drafts and published versions. Preserve the accepted material, its full-envelope digest and transport JSON.

## 2. Target Spec and Effective Design

### 2.1 Primary target

[Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) §4.2, §5, §5.1 and §7 T08.

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | Approved Phase 3 recorded above | §4.2, §5, §5.1, T08 | Requires durable desired and compatibility with existing config storage |

### 2.3 Superseded or excluded content

Worker, PostgreSQL fixture and native paths have separate owners. No schema or contract change is in this corrective Step.

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5 and §5.1 | Store reserved history through existing config version rows | Draft or publish manifest carries textual positive decimal 1 at the legacy column | Publication manifest representation |
| PLAN-REQ-002 | §4.2 and §5.1 | Preserve immutable accepted material and event | Authoritative schemaVersion remains numeric 1, real reader still validates full SHA-256 and event JSON | Publication test and integration |

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

Record exact managed constraint and T08 failure, add focused representation assertions, run RED, convert the version manifest at its owning boundary, run GREEN and release to parent T08.

### 4.2 Test-first strategy

Use existing unit fixtures to isolate the two original numeric version properties. Expect both text assertions fail on the publication commit. Confirm both GREEN with the original numeric accepted-material and event assertions still active.

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | ac67cc3, T08 observed failure | Parent worker and sibling fixture correction | Shared build target and nonowned writes | Isolated build candidate and exact fixes |

### 4.4 Commit boundaries

One corrective path-limited local commit.

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| Version JSON | Required §5 and §5.1 | V20261117_001 constraint requires string decimal schemaVersion | Adapt only the copy written to version history and preserve all other fields | One service and tests | Implement |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| Version manifest shape | PLAN-REQ-001, PLAN-REQ-002 | Real PostgreSQL CHECK plus stored draft and published field tests | Existing ObjectNode and managed constraint | String version history and intact numeric transport/input | Config version and T08 | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| ARCH | Existing Admin service persists through DdcConfigVersionRepository | §5.1 | Convert representation in owning publication service | Step 1, MC-ARCH-001 |
| JSON | Managed migration requires a string representation in only this column | §4.2 numeric event, §5.1 accepted input contract | Copy rather than modify the authoritative envelope | Step 1, MC-JSON-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| Text schema version | Existing Jackson and legacy native persisted manifest | V20261117_001 and existing DdcConfigCanonicalJson | ObjectNode copy uses current artifact format | Reuse | One local helper | Step 1, MC-REUSE-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §4.2 and §5.1 | Add one local conversion method at the owning service. | §7 ordered paths | Add one local conversion method at the owning service. | MC-NAME-001 | Step 1 | PASS |
| Rule 2 | §4.2 and §5.1 | Validate stored schemaVersion representation and preserve strict accepted reader. | §7 ordered paths | Validate stored schemaVersion representation and preserve strict accepted reader. | MC-VALID-001 | Step 1 | PASS |
| Rule 3 | §4.2 and §5.1 | Reuse current three-field envelopes and existing BOs, CQEs and DTOs. | §7 ordered paths | Reuse current three-field envelopes and existing BOs, CQEs and DTOs. | MC-MODEL-001 | Step 1 | PASS |
| Rule 4 | §4.2 and §5.1 | Keep current named service and injection. | §7 ordered paths | Keep current named service and injection. | MC-BEAN-001 | Step 1 | PASS |
| Rule 5 | §4.2 and §5.1 | Use existing Jackson ObjectNode deepCopy and put. | §7 ordered paths | Use existing Jackson ObjectNode deepCopy and put. | MC-UTIL-001 | Step 1 | PASS |
| Rule 6 | §4.2 and §5.1 | Numeric authoritative envelope and text configuration version. | §7 ordered paths | Numeric authoritative envelope and text configuration version. | MC-JSON-001 | Step 1 | PASS |
| Rule 7 | §4.2 and §5.1 | No property change. | §7 ordered paths | No property change. | MC-CONFIG-001 | Step 1 | PASS |
| Rule 9 | §4.2 and §5.1 | One local final storage representation boundary. | §7 ordered paths | One local final storage representation boundary. | MC-PATTERN-001 | Step 1 | PASS |
| Rule 10 | §4.2 and §5.1 | This correction leaves time fields, clocks, timestamps and wire time unchanged. | §7 ordered paths | This correction leaves time fields, clocks, timestamps and wire time unchanged. | MC-TIME-001 | Step 1 | N/A |
| Rule 11 | §4.2 and §5.1 | Keep existing service/repository/Egon Mapper path. | §7 ordered paths | Keep existing service/repository/Egon Mapper path. | MC-ARCH-001 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Not applicable

Reason: Only the top-level schemaVersion JSON scalar type in the legacy version row changes and there is no effect on timestamps, clocks, time conversion, event occurredAt or storage precision.

## 5. Change File Tree

- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`
- MODIFY `docs/egon/plan/2026-12-02-03-08-tenant-ingress-phase3-version-manifest.md`

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

Use a local archive of ac67cc3 Java content and retain independent sibling edits to worker and T08 fixture.

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| Toolchain | mvn -v and mvn -o | Existing Java 25 and local dependencies | Isolated compile and tests |
| Database shape | V20261117_001__tianshu_cloud_delivery_manifests.sql | CHECK ck_config_version_manifest_shape requires textual positive decimal | Sibling disposable real PostgreSQL integration |

### 6.3 Immutable constraints and approved decisions

Use the existing historic storage type. Keep numeric accepted input and numeric Outbox wire field. Preserve existing managed SQL, schema, clocks and dependencies.

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | Stored history uses a copy with text 1 | Legacy shape applies specifically to ddc_config_version.manifest_json and runtime input has a separate table | Retains stored kind and document and existing accepted digest | Assert both shapes and rerun T08 |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Match existing version manifest shape

- Requirements: PLAN-REQ-001, PLAN-REQ-002
- Dependencies: Publication Step ac67cc3 and observed T08 PostgreSQL failure
- Baseline state: Reserved writer emits numeric top-level history schemaVersion
- Observable outcome: Version history uses a textual positive decimal and accepted/wire stay numeric
- End state: Dedicated version representation compatible with the physical legacy table
- Test-first gate: Required — verify draft and published history representation fail on ac67cc3
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`

- Purpose: Pin text schemaVersion in configuration history while checking separately that the authoritative accepted envelope preserves its numeric value and digest.
- Symbols: DdcTenantIngressPublicationServiceTest.java
- Repository evidence: V20261117_001 enforces the existing string decimal schemaVersion.
- Dependencies and consumers: DdcConfigVersionRepository, accepted material reader and T08 shared fixture.
- Why now: Source-confirmed runtime compatibility failure on a managed table.
- Contract/signature changes: Existing signatures preserved. Pin text schemaVersion in configuration history while checking separately that the authoritative accepted envelope preserves its numeric value and digest.
- Input/output and state mapping: Preserve the existing JSON wrapper except the persisted history scalar type.
- Error and edge behavior: Strict digest reading and native version compatibility are retained.
- Standards impact: MC-ARCH-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 6 JSON and Rule 11 existing implementation layer.
- Required change: Pin text schemaVersion in configuration history while checking separately that the authoritative accepted envelope preserves its numeric value and digest.
- Verification contribution: RED or GREEN gates in §8.
- After this file: Verify through the same stored history contract.

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`

- Purpose: Convert the envelope to text schemaVersion only at the existing version history column boundary. Preserve numeric accepted material, canonical digest and event.
- Symbols: DdcTenantIngressPublicationService.java
- Repository evidence: V20261117_001 enforces the existing string decimal schemaVersion.
- Dependencies and consumers: DdcConfigVersionRepository, accepted material reader and T08 shared fixture.
- Why now: Source-confirmed runtime compatibility failure on a managed table.
- Contract/signature changes: Existing signatures preserved. Convert the envelope to text schemaVersion only at the existing version history column boundary. Preserve numeric accepted material, canonical digest and event.
- Input/output and state mapping: Preserve the existing JSON wrapper except the persisted history scalar type.
- Error and edge behavior: Strict digest reading and native version compatibility are retained.
- Standards impact: MC-ARCH-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 6 JSON and Rule 11 existing implementation layer.
- Required change: Convert the envelope to text schemaVersion only at the existing version history column boundary. Preserve numeric accepted material, canonical digest and event.
- Verification contribution: RED or GREEN gates in §8.
- After this file: Verify through the same stored history contract.

#### File 3 — `MODIFY docs/egon/plan/2026-12-02-03-08-tenant-ingress-phase3-version-manifest.md`

- Purpose: Record PostgreSQL failure, focused RED and GREEN and exact local commit paths.
- Symbols: 2026-12-02-03-08-tenant-ingress-phase3-version-manifest.md
- Repository evidence: V20261117_001 enforces the existing string decimal schemaVersion.
- Dependencies and consumers: DdcConfigVersionRepository, accepted material reader and T08 shared fixture.
- Why now: Source-confirmed runtime compatibility failure on a managed table.
- Contract/signature changes: Existing signatures preserved. Record PostgreSQL failure, focused RED and GREEN and exact local commit paths.
- Input/output and state mapping: Preserve the existing JSON wrapper except the persisted history scalar type.
- Error and edge behavior: Strict digest reading and native version compatibility are retained.
- Standards impact: MC-ARCH-001, MC-JSON-001, MC-TEST-001.
- Literal rule enforcement: Rule 6 JSON and Rule 11 existing implementation layer.
- Required change: Record PostgreSQL failure, focused RED and GREEN and exact local commit paths.
- Verification contribution: RED or GREEN gates in §8.
- After this file: Verify through the same stored history contract.

- Validation working directory: isolated Tianshu source archive
- Verification command: `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest,DdcConfigServiceTest,DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- Expected result: Test exit 0.
- Failure returns to: Version history conversion method or source assertion.
- Completion criteria: Both representation REDs, focused GREEN, exact commit and parent fixture handoff.
- Rollback: Revert only this isolated commit before integration if needed.
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationServiceTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`, `docs/egon/plan/2026-12-02-03-08-tenant-ingress-phase3-version-manifest.md`
- Commit: fix(tianshu): match ingress version manifest storage shape

## 8. Test, Validation, and Quality Gates

| Gate/order | Working directory | Command or method | Scope | Expected result | Failure returns to | Requirements/runtime boundary |
| --- | --- | --- | --- | --- | --- | --- |
| RED | Isolated committed writer Step | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest#writesImmutableMaterialAndExactUtcOutboxHintsAfterReadOnlyValidation+previewAndDraftExposeOnlyCodeDifferencesWithoutAnyProvisioning -Dsurefire.failIfNoSpecifiedTests=false test` | Draft and desired history representation | Both textual assertions fail | Owning service | PLAN-REQ-001 |
| GREEN | Isolated corrected candidate | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressPublicationServiceTest,DdcConfigServiceTest,DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` | Publication, draft history, reader, native config and scope | Exit 0 | Owning file | All local |
| T08 | Parent disposable PostgreSQL fixture | Existing MP and real Outbox | Managed constraint through actual writes | Accepted, retry and history work end to end | Parent fixture | All runtime |
| Static | Shared Tianshu repo | `git diff --check` and strict Plan | Exact correction | Exit 0 | Owning path | All static |

## 9. Migration, Compatibility, Rollout, and Rollback

Existing schema contract is retained. Apply no migration or environment action. Parent combines checks in disposable PostgreSQL.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5 and §5.1 | Step 1 | Files 1 and 2 | RED, GREEN, T08 | Actual legacy shape handled |
| PLAN-REQ-002 | §4.2 and §5.1 | Step 1 | Files 1 and 2 | GREEN, T08 | Event and accepted material remain numeric and digest checks pass |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | PostgreSQL assembly contains concurrent sibling work | T08 | Managed constraint and observed physical rollback | Parent and fixture owner | Retest integrated candidate after writer correction |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

Accept the reserved document using the user-approved existing configuration version storage.

### 12.2 Spec consistency

Retain numeric canonical accepted and Outbox contracts.

### 12.3 Repository executability

Use the committed baseline, live DDL evidence and exact isolated Java build.

### 12.4 Test and release completeness

Record focused representation proof and delegate physical integration acceptance to the fixture owner.

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Keep existing service/repository/Egon Mapper path. | Reviewed at Plan level | Record execution evidence |
| MC-REUSE-001 | Applicable | PASS | Reuse existing JSON and Spring transaction boundaries. | Reviewed at Plan level | Record execution evidence |
| MC-DEP-001 | Applicable | PASS | No dependency, migration or configuration change. | Reviewed at Plan level | Record execution evidence |
| MC-NAME-001 | Applicable | PASS | Add one local conversion method at the owning service. | Reviewed at Plan level | Record execution evidence |
| MC-VALID-001 | Applicable | PASS | Validate stored schemaVersion representation and preserve strict accepted reader. | Reviewed at Plan level | Record execution evidence |
| MC-MODEL-001 | Applicable | PASS | Reuse current three-field envelopes and existing BOs, CQEs and DTOs. | Reviewed at Plan level | Record execution evidence |
| MC-CONVERT-001 | Not applicable | N/A | No MapStruct converter changes. Adapt only the JSON value for the existing column. | Reviewed at Plan level | Record execution evidence |
| MC-LOG-001 | Applicable | PASS | Keep existing audit and typed error propagation. | Reviewed at Plan level | Record execution evidence |
| MC-BEAN-001 | Applicable | PASS | Keep current named service and injection. | Reviewed at Plan level | Record execution evidence |
| MC-UTIL-001 | Applicable | PASS | Use existing Jackson ObjectNode deepCopy and put. | Reviewed at Plan level | Record execution evidence |
| MC-JSON-001 | Applicable | PASS | Numeric authoritative envelope and text configuration version. | Reviewed at Plan level | Record execution evidence |
| MC-TIME-001 | Not applicable | N/A | This correction leaves time fields, clocks, timestamps and wire time unchanged. | Reviewed at Plan level | Record execution evidence |
| MC-CONFIG-001 | Applicable | PASS | No property change. | Reviewed at Plan level | Record execution evidence |
| MC-PATTERN-001 | Applicable | PASS | One local final storage representation boundary. | Reviewed at Plan level | Record execution evidence |
| MC-SCOPE-001 | Applicable | PASS | Three exact paths and existing migration unchanged. | Reviewed at Plan level | Record execution evidence |
| MC-TEST-001 | Applicable | PASS | Two focused baseline REDs, isolated GREEN and parent real T08. | Reviewed at Plan level | Record execution evidence |
| MC-BLOCKER-001 | Applicable | PASS | Complete parent PostgreSQL recheck when combined integration is ready. | Reviewed at Plan level | Record execution evidence |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

Preserve existing command, query and persistence BO signatures. Apply the stored JSON scalar representation in the owning service.

## Backend generation and dependency evidence

No generator, dependency or migration changes.

## Intent-preserving planning revisions

PostgreSQL T08 observed the old managed config version shape. The parent approved a path-limited corrective Step.

## Corrective execution evidence

- Disposable PostgreSQL T08 recorded `ddc_config_version_t0` CHECK failures with `ck_config_version_manifest_shape` on the original accepted publication. The existing V20261117_001 source confirms the positive decimal string requirement. A separate synthetic foreign-source test row also supplied an empty fixture manifest and belongs to the fixture owner.
- Isolated RED on ac67cc3 ran two tests. Both history assertions expected textual 1 and observed Java null from the numeric JSON field. Two failures, zero errors.
- Isolated corrective GREEN ran 49 tests. Zero failures, zero errors and zero skips. This covered draft and accepted publication history, the unchanged numeric authoritative input and event, actual immutable decoder, and existing config and scope regressions.
- Strict Plan validation and path-limited staged diff checks passed. This correction writes only a copy of the history envelope as text; authoritative accepted material is still hashed as the original numeric envelope.
- The actual accepted row and transaction rollback recheck uses the sibling disposable PostgreSQL fixture. The fixture owner received the verified candidate and the exact publication source path.

| Manual checks | Execution result |
| --- | --- |
| MC-ARCH-001, MC-REUSE-001, MC-NAME-001, MC-PATTERN-001 | PASS. Single local conversion at the existing publication service and no new dependency boundary. |
| MC-DEP-001, MC-CONFIG-001, MC-SCOPE-001 | PASS. Exactly two Java paths and this Plan. Existing managed migration and properties are preserved. |
| MC-VALID-001, MC-MODEL-001, MC-JSON-001 | PASS. Draft and published history string assertions and the unchanged authoritative numeric and digest assertions execute together. |
| MC-LOG-001, MC-BEAN-001, MC-UTIL-001 | PASS. Existing qualified service, accepted audit and Jackson deepcopy behavior retained. |
| MC-CONVERT-001, MC-TIME-001 | N/A. Existing business converters and time boundaries are untouched. |
| MC-TEST-001, MC-BLOCKER-001 | PASS. Actual PostgreSQL defect, focused RED/GREEN, and runtime integration handoff recorded. |

Literal rules 1, 2, 3, 4, 5, 6, 7, 9 and 11 pass on the exact scoped diff and 49 focused tests. Rule 10 has no affected time boundary.
