# Phase 3 Tianshu owner calls and prepared material

| Field | Value |
| --- | --- |
| Document | 2026-12-02-02-25-tenant-ingress-phase3-owner-material.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 02:25 America/Los_Angeles |
| Updated | 2026-12-02 02:56 America/Los_Angeles |
| Owner | Tianshu ingress owner client and material |
| Repository | tianshu-service |
| Scope | Command factory, outbound owner HTTP adapter and PREPARED runtime material |
| Source Requirement | User Phase 3 authorization and exact parent owner allocation |
| Baseline Revision | 6bd91ea899be06cf937f417823865612ddd8281f and sibling-local DTO/intent sources |
| Implements Spec | [Tenant ingress technical contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | tenant-ingress-phase0-v1 + phase2-compat-v1 + Phase 3 clarification §5.1 |
| Effective Specs | [Tenant ingress technical contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | None |
| Supersedes | None |
| Superseded By | None |
| Related Plans | [Intake](2026-12-02-02-20-tenant-ingress-phase3-intake.md) |

## 1. Summary

Use a bounded, typed immutable command, protected owner transport, and the shared Phase 2 material codec for preparation. This Step introduces only the client/factory/configuration and their focused tests. The controlling workflow owns scheduling, SQL, Outbox, publication, errors, and progress.

## 2. Target Spec and Effective Design

Contract §3, §4.1, §4.2 and §5/5.1 with T08/T09. Use owner implementations Shoubing 9f5e7f8 and Jianshen 82a4708 as wire sources. The flat Shoubing payload consists of changeId, originChangeId, bindingCode, desiredRevision, requestDigest, environment, mode, name, host, authHost, initialAdminSubject, identityTenantId and applications. Execute adds step from IDENTITY and CLIENTS. Both endpoints require PHASE 3 scope service:tenant-ingress:identity-provision. Decode its exact receipt with outcome, step, change/origin/code/revision/digest/environment/mode/ID/code/admin/current states, issuer and apps. Create validation may be unassigned or prove prior owner facts. Committed identity proves real positive tenant, mode-specific states and opaque exact subject for create. Clients validate exact issuer/callbacks/app set and scopes and reject extra fields. Adopt matches requested ID. The material factory independently matches the verified current identity ID. The workflow compares the generated ID across separate IDENTITY and CLIENTS receipts using the shared readIdentity API. The codec matches the original command, exact step and canonical bytes before returning the identity ID and create admin subject.

Sword request contains changeId, bindingCode, desiredRevision, requestDigest, environment, identityTenantId, mode, adminSubject and applications. Sword response omits origin and mode. Its exact echo fields and PROVISIONED/PRESERVED outcome validate the authenticated response. Adopt accepts PRESERVED only. Use scope service:tenant-ingress:authorization-execute.

HTTPS only in this Step. Parse fixed execute URLs, derive Shoubing validate path from the same configured HTTPS origin, and pin the source registration, appId, issuer, audience, context and tenant. Proxy and redirects are disabled. The total budget for token acquisition, request, bounded response and decode is 5 seconds. A response body over 1 MiB, wrong content type, invalid scope authority or malformed response becomes a stable 503. Explicit owner 409 becomes a local conflict with a fixed code. No automatic HTTP replay, body echo or secret in an error. Outbound calls fail before token acquisition when an actual SQL transaction is active.

The material uses existing Phase 2 routes with all app entries sorted, active subset config and matching issuer bindings, and exact expected public shapes. Both create and adopt require the exact per-host HTTPS application resource derived by the implemented Shoubing owner. All callbacks target the contract paths at the current app Host. The same trusted configuration owns public workbench versions and environments. Disabled emits no public config or issuer binding and requires a previously allocated real tenant ID. An unassigned disabled intent takes the orchestrator-only path in contract §5.1. No persistence or SERVING transition here.

## 3. Effective Requirements and Acceptance

| Requirement | Source | Acceptance |
| --- | --- | --- |
| PLAN-REQ-001 | §5.1 origin and immutable desired | Exact current command, original freeze/replay and only added transport step |
| PLAN-REQ-002 | §3/§5 authenticated owner actions | Fixed scoped owned paths, exact proof/echo matching and bounded no-sql HTTPS |
| PLAN-REQ-003 | §4.1/§4.2/§5.1 complete PREPARED | Canonical codec-approved four-app and disabled materials without private or fake fields |
| PLAN-REQ-004 | §6/7 local Phase 3 evidence | Loopback RSA HTTPS and canonical codec proof with owner orchestration outside this Step |

## 4. Implementation Strategy and Dependency Order

Component and contract tests prove current/frozen commands, live loopback wire and real material acceptance. First capture behavior with a minimal compiling adapter and no successful transport/manifest path, then complete the bounded implementation. The HTTP strict parser is reused for persisted CLIENTS material reconstruction. Existing layout and mounted installed dependencies are preserved. The command factory returns the SHA-256 of the canonical command for the management ledger origin definition constraint. The embedded requestDigest retains the source document digest on replay. Invalid current owner command values return a stable 400 before network access. Invalid stored data returns 503.

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence |
| --- | --- | --- |
| Typed command and original freeze | Required §5.1 | Owner DTOs require immutable identifiers and desired syntax per original operation |
| Fixed HTTP client | Required §3/5.1 | Starter token client already supplies bounded token acquisition. Feed lease path has its own schema |
| Phase 2 material codec | Required §4.2 | Shared codec validates fixed route and exact public config identity binding |
| Server deployment profile input | Required §4.1/§5.1 | Phase 0 fixture IDs/versions are examples only |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point |
| --- | --- | --- |
| Command and replay | PLAN-REQ-001 | Immutable historical name/apps/revision preserve supplied digest |
| Owner network | PLAN-REQ-002, PLAN-REQ-004 | Valid request reaches actual TLS listener and matching response returns |
| Prepared runtime material | PLAN-REQ-003 | Full real codec shape decode and app-disable cases |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision |
| --- | --- | --- |
| Architecture | Admin traditional layers | Component-owned service, config and immutable BO. No database or API Controller changes |
| Validation | Shared Phase 2 codec and bounded strict Jackson path | Reuse both and validate exact owner proof before projection |
| Injection | Existing named Spring Beans and Lombok | Add named config and Beans, final Fields where managed, exact Qualifiers for shared components |

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision |
| --- | --- | --- | --- | --- |
| Token authority | IdpServiceOAuth2Client | authorizeBounded, invalidateBounded and IdpServiceTokenRequest | Existing explicit issuer and bounded caller support | Reuse |
| Outbound bounded transport | Java HttpClient and HTTP lease source | sendAsync plus byte-limiting body and remaining monotonic budget | Lease class fixes a different path and schema | Match JDK implementation with independent fixed paths |
| Canonical JSON | TenantIngressMaterialCodec | canonicalBytes, digest and decode | Existing common implementation supports every needed shape | Reuse |
| Persistence | Tianshu existing managed owner storage | DdcTenantIngressIntentBO selected by workflow | This factory consumes immutable storage values only | Keep writes in the parent path |
| Test TLS | DdcConfigWorkloadVerifierTest | Loopback HTTPS with one local RSA certificate | Fixture pattern is test-only | Reuse pattern with no new build dependency |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Role-specific types | Strict and focused suite | Step 1 | PASS design |
| Rule 2 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Boundary and exact proof checks | Strict and focused suite | Step 1 | PASS design |
| Rule 3 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Immutable carriers | Strict and focused suite | Step 1 | PASS design |
| Rule 4 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Named Beans and safe logs | Strict and focused suite | Step 1 | PASS design |
| Rule 5 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | JDK/shared utilities | Strict and focused suite | Step 1 | PASS design |
| Rule 6 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Boot Jackson and canonical codec | Strict and focused suite | Step 1 | PASS design |
| Rule 7 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Shared default-off config | Strict and focused suite | Step 1 | PASS design |
| Rule 9 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Owner transport and receipt parser separation | Strict and focused suite | Step 1 | PASS design |
| Rule 10 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Monotonic Duration budgets | Strict and focused suite | Step 1 | PASS design |
| Rule 11 | Effective Java/CQE contract | Existing Admin and Starter | §7 ordered files | Traditional architecture and no new persistence | Strict and focused suite | Step 1 | PASS design |

### 4.9 Time semantics and conversion contract

Time contract: Required

| Time ID | Fields/symbols | Semantics | Java/runtime type | Storage policy | Wire policy | Business zone source | Display zone source | Boundary / DST rules | Precision / Clock | Compatibility | Verification |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TIME-001 | Client total elapsed budget | Duration | Duration | Not persisted | Internal | Not applicable: monotonic elapsed | Not applicable: owner transport | Cancel request/body on timeout, no wall clock reset | System.nanoTime and declared fixed budget | No existing credential time policy change | Step 1 TEST-002 delayed body and timeout |

## 5. Change File Tree

| Operation and exact path | Step | Responsibility |
| --- | --- | --- |
| CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactoryTest.java` | Step 1 | Verify current and frozen origin command compatibility |
| CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/HttpDdcTenantIngressProvisioningClientTest.java` | Step 1 | Prove true HTTPS transport and transaction exclusion |
| CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressMaterialFactoryTest.java` | Step 1 | Prove complete Phase 2 material and deployment wiring |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressProvisionCommandBO.java` | Step 1 | Define the immutable provisioning command |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProvisioningProperties.java` | Step 1 | Bind deployment-owned owner endpoints and public workbench metadata |
| CREATE `stellar-enclosure-tianshu-admin/src/main/resources/tenant-ingress/application-profile.json` | Step 1 | Define the single fixed route and app profile |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactory.java` | Step 1 | Assemble current and durable historical command forms |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningClient.java` | Step 1 | Freeze the three owner interaction methods |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressOwnerReceiptCodec.java` | Step 1 | Parse and verify exact committed owner response shape |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/HttpDdcTenantIngressProvisioningClient.java` | Step 1 | Send bounded typed SERVICE calls over fixed TLS |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressMaterialFactory.java` | Step 1 | Derive exact prepared runtime material |
| CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProvisioningConfiguration.java` | Step 1 | Wire named feature-scoped beans |

## 6. Prerequisites, Constraints, and Plan Clarifications

Read-only shared source from the concurrent owners supplies the input BOs, existing exception and approved Admin POM. Use a temporary detached archive of the current Tianshu baseline with the exact needed candidate and sibling dependency files overlaid. The compile/test target is local to the archive. Use existing offline Java 25/Maven artifacts, preserve the shared POM/worktree and no further dependencies. No live HTTP targets, Maven deploy, image or K8s. Defaults remain inert. HTTPS loopback tests use a process-owned RSA fixture and synthetic client registration.

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Implement owner transport and codec-verified preparation

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Dependencies: 6bd91ea, installed final Shoubing Starter, shared immutable intent/document BO and generic exception, both committed owner wire contracts
- Baseline state: Holder and Sword routes exist; Tianshu has the Phase 2 codec but no production provisioning transport or material builder.
- Observable outcome: A validated immutable command reaches the exact authenticated owner via HTTPS, resulting in a strictly checked original receipt and a full PREPARED manifest for the current identity.
- End state: Parent can wire exact beans, same transport and codec checks pass with absent and enabled settings, and the Step is committed locally.
- Test-first gate: Required for origin replay, true wire contract and material shape. Start candidate against the absent or deliberately incomplete adapter before completing implementation.
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactoryTest.java`

- Purpose: Verify current and frozen origin command compatibility.
- Symbols: DdcTenantIngressProvisionCommandFactoryTest.
- Repository evidence: DdcTenantIngressDocumentBO and DdcTenantIngressIntentBO define the immutable external inputs.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Establish the failing contract before production implementation.
- Contract/signature changes: Freeze string IDs, digest, app sort order and actual historical definition. Reject changed origin tuple, unknown JSON and inventing an ID for create.
- Input/output and state mapping: Freeze string IDs, digest, app sort order and actual historical definition. Reject changed origin tuple, unknown JSON and inventing an ID for create.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Freeze string IDs, digest, app sort order and actual historical definition. Reject changed origin tuple, unknown JSON and inventing an ID for create.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 2 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/HttpDdcTenantIngressProvisioningClientTest.java`

- Purpose: Prove true HTTPS transport and transaction exclusion.
- Symbols: HttpDdcTenantIngressProvisioningClientTest.
- Repository evidence: DdcConfigWorkloadVerifierTest uses keytool RSA loopback HttpsServer.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Establish the failing contract before production implementation.
- Contract/signature changes: Measure the exact owner paths and request field shapes on the socket. Reject redirects, excessive or stalled HTTP bodies, false echoes, unknown fields and upstream auth-failure. Capture exact bounded SERVICE token request and verify no token/payload escapes error.
- Input/output and state mapping: Measure the exact owner paths and request field shapes on the socket. Reject redirects, excessive or stalled HTTP bodies, false echoes, unknown fields and upstream auth-failure. Capture exact bounded SERVICE token request and verify no token/payload escapes error.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Measure the exact owner paths and request field shapes on the socket. Reject redirects, excessive or stalled HTTP bodies, false echoes, unknown fields and upstream auth-failure. Capture exact bounded SERVICE token request and verify no token/payload escapes error.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 3 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressMaterialFactoryTest.java`

- Purpose: Prove complete Phase 2 material and deployment wiring.
- Symbols: DdcTenantIngressMaterialFactoryTest.
- Repository evidence: TenantIngressMaterialCodec public decode and config-snapshots example define valid material.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Establish the failing contract before production implementation.
- Contract/signature changes: Build all four exact configs for create/adopt and partial enabled apps. Decode, canonical reparse and hash repeat. Reject inconsistent proof, malicious callbacks and unknown/secret receipt keys. Verify default-off and true properties Beans.
- Input/output and state mapping: Build all four exact configs for create/adopt and partial enabled apps. Decode, canonical reparse and hash repeat. Reject inconsistent proof, malicious callbacks and unknown/secret receipt keys. Verify default-off and true properties Beans.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Build all four exact configs for create/adopt and partial enabled apps. Decode, canonical reparse and hash repeat. Reject inconsistent proof, malicious callbacks and unknown/secret receipt keys. Verify default-off and true properties Beans.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 4 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressProvisionCommandBO.java`

- Purpose: Define the immutable provisioning command.
- Symbols: DdcTenantIngressProvisionCommandBO.
- Repository evidence: Existing DdcTenantIngressDocumentBO uses defensive collection copies.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Exactly thirteen wire fields as specified in §2. Capture a defensive list and validate identity/create/adopt shape.
- Input/output and state mapping: Exactly thirteen wire fields as specified in §2. Capture a defensive list and validate identity/create/adopt shape.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Exactly thirteen wire fields as specified in §2. Capture a defensive list and validate identity/create/adopt shape.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 5 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProvisioningProperties.java`

- Purpose: Bind deployment-owned owner endpoints and public workbench metadata.
- Symbols: DdcTenantIngressProvisioningProperties.
- Repository evidence: Existing OAuth typed context supports PLATFORM and exact TENANT owner.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Default off with empty settings. On enable validate exact HTTPS owner paths, fixed issuer/audience/registration and context, public metadata, per-app capability lists, clean host/URI and no credential/query/fragment.
- Input/output and state mapping: Default off with empty settings. On enable validate exact HTTPS owner paths, fixed issuer/audience/registration and context, public metadata, per-app capability lists, clean host/URI and no credential/query/fragment.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Default off with empty settings. On enable validate exact HTTPS owner paths, fixed issuer/audience/registration and context, public metadata, per-app capability lists, clean host/URI and no credential/query/fragment.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 6 — `CREATE stellar-enclosure-tianshu-admin/src/main/resources/tenant-ingress/application-profile.json`

- Purpose: Define the single fixed route and app profile.
- Symbols: Fixed appCode, shortCode and routes.
- Repository evidence: Package-scoped TenantIngressRoutePolicy supplies the approved path set.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Include all four apps and auth receiver, all exact routes and sorted lexical path arrays. No fixture Host, identities or environment metadata.
- Input/output and state mapping: Include all four apps and auth receiver, all exact routes and sorted lexical path arrays. No fixture Host, identities or environment metadata.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Include all four apps and auth receiver, all exact routes and sorted lexical path arrays. No fixture Host, identities or environment metadata.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 7 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactory.java`

- Purpose: Assemble current and durable historical command forms.
- Symbols: current, origin, canonical.
- Repository evidence: DdcTenantIngressDocumentBO digest and DdcTenantIngressIntentBO original definition are the owning data.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Current reads the validated document fields and sorts apps. Origin strictly decodes exact original JSON, cross-checks ledger immutable facts and keeps original change, name, revision, digest and apps.
- Input/output and state mapping: Current reads the validated document fields and sorts apps. Origin strictly decodes exact original JSON, cross-checks ledger immutable facts and keeps original change, name, revision, digest and apps.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Current reads the validated document fields and sorts apps. Origin strictly decodes exact original JSON, cross-checks ledger immutable facts and keeps original change, name, revision, digest and apps.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 8 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningClient.java`

- Purpose: Freeze the three owner interaction methods.
- Symbols: validateIdentity, executeIdentity, executeAuthorization.
- Repository evidence: Current Shoubing and Jianshen controllers expose private flat JSON owner entry points.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: All methods accept the approved BO and appropriate extra step or verified facts. Return a canonical bounded original receipt or a stable 409/503 error.
- Input/output and state mapping: All methods accept the approved BO and appropriate extra step or verified facts. Return a canonical bounded original receipt or a stable 409/503 error.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: All methods accept the approved BO and appropriate extra step or verified facts. Return a canonical bounded original receipt or a stable 409/503 error.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 9 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressOwnerReceiptCodec.java`

- Purpose: Parse and verify exact committed owner response shape.
- Symbols: identity receipt, authorization receipt and CLIENTS proof matching.
- Repository evidence: Shoubing flat receipt explicitly serializes nullable fields. Sword replies with only its nine frozen fields.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Reject duplicate/extra/missing fields, wrong modes/states/scopes, identity cross-match and invalid callback-to-issuer/Host tuple. Provide canonical receipt bytes to HTTP and typed approved app registration values to material.
- Input/output and state mapping: Reject duplicate/extra/missing fields, wrong modes/states/scopes, identity cross-match and invalid callback-to-issuer/Host tuple. Provide canonical receipt bytes to HTTP and typed approved app registration values to material.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Reject duplicate/extra/missing fields, wrong modes/states/scopes, identity cross-match and invalid callback-to-issuer/Host tuple. Provide canonical receipt bytes to HTTP and typed approved app registration values to material.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 10 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/HttpDdcTenantIngressProvisioningClient.java`

- Purpose: Send bounded typed SERVICE calls over fixed TLS.
- Symbols: HttpDdcTenantIngressProvisioningClient.
- Repository evidence: Starter IdpServiceOAuth2Client.authorizeBounded and HTTP lease source share bounded transport semantics.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Build only expected JSON wire fields. Check no ambient SQL transaction, bounded total token+TLS+body budget, no redirect/proxy, 1 MiB maximum UTF-8 JSON. 401 invalidates cached token within remaining budget without replay.
- Input/output and state mapping: Build only expected JSON wire fields. Check no ambient SQL transaction, bounded total token+TLS+body budget, no redirect/proxy, 1 MiB maximum UTF-8 JSON. 401 invalidates cached token within remaining budget without replay.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Build only expected JSON wire fields. Check no ambient SQL transaction, bounded total token+TLS+body budget, no redirect/proxy, 1 MiB maximum UTF-8 JSON. 401 invalidates cached token within remaining budget without replay.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 11 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressMaterialFactory.java`

- Purpose: Derive exact prepared runtime material.
- Symbols: prepared.
- Repository evidence: Existing TenantIngressMaterialCodec and Phase 0 sample prescribe decoded structure.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Select authenticated app registration per enabled requested app. Material contains ID, canonical Hosts, revision, sorted routes/configs and exact issuer bindings. Disabled uses empty configs/bindings and disabled fixed profile. Validate with real codec before returning canonically ordered JsonNode.
- Input/output and state mapping: Select authenticated app registration per enabled requested app. Material contains ID, canonical Hosts, revision, sorted routes/configs and exact issuer bindings. Disabled uses empty configs/bindings and disabled fixed profile. Validate with real codec before returning canonically ordered JsonNode.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Select authenticated app registration per enabled requested app. Material contains ID, canonical Hosts, revision, sorted routes/configs and exact issuer bindings. Disabled uses empty configs/bindings and disabled fixed profile. Validate with real codec before returning canonically ordered JsonNode.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

#### File 12 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProvisioningConfiguration.java`

- Purpose: Wire named feature-scoped beans.
- Symbols: ddcTenantIngressProvisionCommandFactory, ddcTenantIngressProvisioningClient, ddcTenantIngressMaterialFactory.
- Repository evidence: DdcTenantIngressConfiguration and AiOptimization config use named beans, existing Jackson2 mapper and service token client.
- Dependencies and consumers: Scoped to this Step's approved owner APIs, sibling BOs and the parent orchestration caller.
- Why now: Build on the tested contract and earlier implementation inputs.
- Contract/signature changes: Always wire command factory. Enable network, receipt codec and material beans only under provisioning.enabled. Own the constructed no-proxy HttpClient lifecycle through the adapter.
- Input/output and state mapping: Always wire command factory. Enable network, receipt codec and material beans only under provisioning.enabled. Own the constructed no-proxy HttpClient lifecycle through the adapter.
- Error and edge behavior: Boundary violations fail closed and persist no object from this adapter. See exact responsibility and §2 cases.
- Standards impact: MC-ARCH-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001. Immutable BO and named Spring or pure fixed fixture according to the file role.
- Literal rule enforcement: Rule 1 semantic names, Rule 2 exact boundary rules, Rule 3 immutable and typed models, Rule 4 named Beans and safe logging, Rule 5 JDK and existing components, Rule 6 Jackson, Rule 7 default-off, Rule 9 separated proven responsibilities, Rule 10 elapsed Duration, Rule 11 existing traditional layers.
- Required change: Always wire command factory. Enable network, receipt codec and material beans only under provisioning.enabled. Own the constructed no-proxy HttpClient lifecycle through the adapter.
- Verification contribution: Scoped Step suite in §8 proves the listed file boundary.
- After this file: Its stated behavior is available to the next approved candidate file.

- Validation working directory: Isolated temporary archive of /Users/mario/SelfProject/Stellar-Enclosure/tianshu-service.
- Verification command: mvn -B -o -Dmaven.repo.local=/Users/mario/maven/repository -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressProvisionCommandFactoryTest,HttpDdcTenantIngressProvisioningClientTest,DdcTenantIngressMaterialFactoryTest,DdcTenantIngressHttpTest,DdcTenantIngressLeaseServiceTest,DdcTenantIngressConnectorTest -Dsurefire.failIfNoSpecifiedTests=false test
- Expected result: All selected tests pass with zero failures/skips and strict structure/diff gate.
- Failure returns to: Owning ordered file and exact boundary. Preserve other workspace edits.
- Completion criteria: Core real HTTP, negative receipt and valid full/empty material tests pass with exact scope and all standards gates.
- Rollback: Revert the single repository-local commit before deployment. No database or runtime artifacts are in this review.
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactoryTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/HttpDdcTenantIngressProvisioningClientTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressMaterialFactoryTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressProvisionCommandBO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProvisioningProperties.java`, `stellar-enclosure-tianshu-admin/src/main/resources/tenant-ingress/application-profile.json`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisionCommandFactory.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningClient.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressOwnerReceiptCodec.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/HttpDdcTenantIngressProvisioningClient.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressMaterialFactory.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProvisioningConfiguration.java`, `docs/egon/plan/2026-12-02-02-25-tenant-ingress-phase3-owner-material.md`
- Commit: feat(ingress): prepare verified owner provisioning and runtime material

## 8. Test, Validation, and Quality Gates

TEST-001 verifies immutable original/current commands, stale or altered original facts and stable canonical JSON. TEST-002 executes exact owner requests over a disposable local HTTPS socket and covers strict body, status, redirect, delayed response and transaction refusal. TEST-003 verifies all four public config shapes, stable build metadata, no private response fields, owner proof/identity mismatch, disabled behavior and actual shared decoder/hash. Review exact git scope and validate this file with the writing-plan strict validator.

## 9. Migration, Compatibility, Rollout, and Rollback

No DDL, persistence or public endpoint change in this Step. Off is safe without deployment settings. Parent later commits the orchestration and runtime ownership. Phase 4 needs protected TLS addresses for both owners, matching SERVICE verification tuples and permission/catalog metadata. Existing plaintext Service URLs are unsupported by this adapter. Existing Phase 2 serves via its current read path.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Step | Evidence |
| --- | --- | --- |
| PLAN-REQ-001 | Step 1 | TEST-001 |
| PLAN-REQ-002 | Step 1 | TEST-002 |
| PLAN-REQ-003 | Step 1 | TEST-003 |
| PLAN-REQ-004 | Step 1 | TEST-001, TEST-002, TEST-003 |

## 11. Risks, Blockers, and User Decisions

The isolated network fixture proves TLS/HTTP behavior with synthetic credential output and real RSA transport. Live owner credentials and published permissions remain Phase 4 work. The transport deliberately has no live plaintext exception in this Step. Never call owner transport inside a transaction. Retrying after process loss must use immutable stored receipts and parent transaction orchestration. Configuration changes after sealing do not regenerate already persisted material.

## 12. Review and Acceptance

The parent approved the 13-path design before production behavior edits. The execution record below tracks the scoped local verification.

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-REUSE-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-DEP-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-NAME-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-VALID-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-MODEL-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-CONVERT-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-LOG-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-BEAN-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-UTIL-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-JSON-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-TIME-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-CONFIG-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-PATTERN-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-SCOPE-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-TEST-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |
| MC-BLOCKER-001 | Applicable | PASS | §4.7–4.9 and ordered Step 1 gate | Design uses existing bounded authority/canonical contracts and exact source scope | Recheck in candidate |

PASS — Ready for user review

## 13. Step 1 Execution and Final Audit

The temporary archive exposed nine behavior tests against deliberately incomplete adapter and material paths. Four failures and two errors captured missing owner HTTP behavior and codec acceptance. The first complete implementation passed all nine. The final isolated reactor includes the verified persisted receipt entry point, context binding, the origin SHA-256 ledger contract, an invalid command boundary, and three existing Phase 2 test classes. The exact command is in Step 1. Evidence is in `/tmp/tianshu-owner-contract-red.log` and `/tmp/tianshu-owner-contract-candidate.log`. Runtime Phase 4 endpoints, credentials and metadata were outside this authorized Step.

### 13.1 Manual Checks on the candidate

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Provisioning configuration and four service boundaries under Admin service/ingress | Existing traditional layout | None |
| MC-REUSE-001 | Applicable | PASS | TenantIngressMaterialCodec, TenantIngressFormats, IdpServiceOAuth2Client | Existing decoding, canonical hashing and SERVICE authorization reused | None |
| MC-DEP-001 | Applicable | PASS | Only scoped source, test, profile and plan paths | Existing reactor and dependencies | None |
| MC-NAME-001 | Applicable | PASS | ProvisionCommandBO, OwnerReceiptCodec, MaterialFactory | Owner and prepared roles remain explicit | None |
| MC-VALID-001 | Applicable | PASS | Command, exact endpoint properties, receipt tests | Foreign ID, revision/digest, callback and JSON fields fail closed | None |
| MC-MODEL-001 | Applicable | PASS | Immutable command, decoded receipt, properties and intent BOs | Collection inputs copied and exact wire fields explicit | None |
| MC-CONVERT-001 | Applicable | PASS | ProvisionCommandFactory and MaterialFactory | Explicit conversion at schema boundaries with shared validation | None |
| MC-LOG-001 | Applicable | PASS | HTTP transport logs exception type only and tests use body canaries | Fixed errors carry zero upstream payload or token data | None |
| MC-BEAN-001 | Applicable | PASS | ProvisioningConfiguration and ApplicationContextRunner | Exact named beans and enabled/off binding | None |
| MC-UTIL-001 | Applicable | PASS | JDK HttpClient, Duration, URI, Jackson and shared Starter | Existing libraries cover transport and public schema | None |
| MC-JSON-001 | Applicable | PASS | Jackson duplicate/trailing checks; public material shared decode | Explicit arrays, types, nulls and canonical UTF-8 | None |
| MC-TIME-001 | Applicable | PASS | Monotonic total budget and delayed body case | Timeout and cancellation proven on loopback transport | None |
| MC-CONFIG-001 | Applicable | PASS | TLS-only exact configured routes and default-off test | Phase 4 supplies endpoint and public metadata tuples | Phase 4 configuration |
| MC-PATTERN-001 | Applicable | PASS | Factory, port, codec and typed properties | Pattern used at actual owner and material boundaries | None |
| MC-SCOPE-001 | Applicable | PASS | §5 file list and exact commit path audit | Single bounded Step with shared tree preserved | None |
| MC-TEST-001 | Applicable | PASS | Isolated RED and focused regression logs | Behavioral failures followed by clean verified tests | None |
| MC-BLOCKER-001 | Applicable | PASS | Exact command/profile, checked origin digest and independent test/diff gates | No unresolved Step-local implementation issue | None |

### 13.2 Literal rules on the candidate

| Rule | Applicability | Status | Diff evidence | Validation evidence | Finding | Action |
| --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | Applicable | PASS | ProvisionCommandBO, MaterialFactory | Strict plan and focused compile | Names encode immutable facts and responsibility | None |
| Rule 2 | Applicable | PASS | Request/receipt exact validation, SSL fixed endpoints | True HTTPS tests and malformed field regressions | Boundaries reject inconsistent owner facts | None |
| Rule 3 | Applicable | PASS | Immutable command/receipt/profile records | Replay equality and stable order tests | Owned arrays defensively copied | None |
| Rule 4 | Applicable | PASS | Named Qualifiers, conditional Beans and safe exception logging | Enabled/off context and body canary assertions | Existing Spring injection and safe log convention | None |
| Rule 5 | Applicable | PASS | Starter token and material codecs, JDK transport | Existing offline Maven reactor | No dependency expansion | None |
| Rule 6 | Applicable | PASS | Exact Jackson node shapes and canonical codec | Malformed and replay JSON tests | Typed values and canonical bytes enforced | None |
| Rule 7 | Applicable | PASS | Typed deployment properties and no default coordinates | TLS-only and default-off context tests | Runtime owner values come from deployment configuration | Phase 4 configuration |
| Rule 9 | Applicable | PASS | Separate I/O, owner authority parsing and material projection | Six focused and regression classes | Service responsibilities independently exercised | None |
| Rule 10 | Applicable | PASS | Duration and System.nanoTime | Stalled body handling test | Total elapsed budget spans token, transport and decode | None |
| Rule 11 | Applicable | PASS | Existing traditional Admin paths | Exact file inventory and reactor test | No persistence or generic service changes | None |
