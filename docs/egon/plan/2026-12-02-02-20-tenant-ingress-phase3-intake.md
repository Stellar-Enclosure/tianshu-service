# Phase 3 Tianshu tenant ingress document intake

| Field | Value |
| --- | --- |
| Document | 2026-12-02-02-20-tenant-ingress-phase3-intake.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 02:20 PST |
| Updated | 2026-12-02 02:28 PST |
| Owner | Tianshu Admin ingress intake |
| Repository | tianshu-service |
| Scope | Fixed Schema, bounded YAML, immutable BO, feature errors, approved Admin dependency |
| Source Requirement | Phase 3 intake delegation and approved dependency choice |
| Baseline Revision | 6bd91ea899be06cf937f417823865612ddd8281f |
| Implements Spec | [Tenant ingress technical contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | Phase 0 and Phase 3 clarification blob 62382eae2cf477a1224252ca670cc22f464f0ccb |
| Effective Specs | [Tenant ingress technical contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md), [Approved dependency](../spec/2026-12-02-tenant-ingress-phase3-dependency.md), [Frozen schema](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/tenant-ingress.schema.json) |
| Depends On Plans | None |
| Supersedes | None |
| Superseded By | None |
| Related Plans | [Scope](2026-12-02-01-52-tenant-ingress-phase3-scope.md), [Persistence](2026-12-02-tenant-ingress-phase3-persistence.md) |

## 1. Summary

Accept and freeze a strict tenant ingress v1 document for the parent workflow. The existing request and authorization boundaries remain with their owners. Send typed immutable facts and a digest of deterministic canonical JSON.

## 2. Target Spec and Effective Design

The primary contract §5 and §5.1 authorizes a strict Draft-07 document, bounded safe YAML and canonical input. The dependency review authorizes com.networknt:json-schema-validator:2.0.5 only in Admin and transitive itu:1.14.0 with the existing Jackson line. T08 provides collision and input checks, while persistence, scope and production rollout are governed by separate Steps.

## 3. Effective Requirements and Acceptance

| ID | Specification | Evidence |
| --- | --- | --- |
| PLAN-REQ-001 | §5 frozen Schema and bullet 8 YAML guard | Exercise all used Draft-07 keywords, safe parser limits, fixed checksum and no arbitrary schema retrieval. |
| PLAN-REQ-002 | §5 bullets 1–4 | Within-document binding and derived host conflicts are 409, malformed values 400. Exact validated string IDs remain unchanged. |
| PLAN-REQ-003 | §5.1 canonical immutable material | DdcTenantIngressDocumentBO freezes sorted tenant/app facts, canonical UTF-8 payload and SHA-256. |
| PLAN-REQ-004 | Approved dependency review | Admin only, existing Jackson/SnakeYAML versions and dependency graph additions verified offline. |

## 4. Implementation Strategy and Dependency Order

Use the existing traditional Admin service/config/model packages. The DTO is directly assembled from the validated protocol tree using exact field semantics and the local material codec. No ordinary entity or Converter is introduced. The service path composes safe reader, compiled schema, local invariants and canonical freeze. It neither consults prior state nor mutates storage.

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Decision |
| --- | --- | --- | --- |
| Complete Draft-07 | Required §5 | Existing victools is a generator. Generic config YAML safety has no frozen schema. | Add only the approved validator. |
| Defensive parser | Required §5 item 8 | SnakeYAML 2.6 supplies bounded compose. Map-based loading can lose type and duplicate key fidelity without dedicated configuration. | Existing AST reader plus bounded JSON conversion, no second parser dependency. |
| Immutable input | Required §5.1 | Shoubing Starter already provides TenantIngressMaterialCodec canonical bytes and digest, and the parent consumes typed facts. | Existing codec and one immutable document BO. |
| Feature errors | Required local status semantics | Admin configured scope and generic advice are independent consumers. | Handle only the new intake/workflow exception. |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Order |
| --- | --- | --- | --- |
| Strict YAML intake | PLAN-REQ-001 through PLAN-REQ-004 | Generic YAML accepts an input that the fixed tenant ingress profile must reject. | Fixtures first, dependency, schema, contracts, feature entry and error adapter, then verification. |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision |
| --- | --- | --- |
| Layering | Existing Tianshu Admin service, model and config packages | Retain traditional layer owners. |
| Validation | SnakeYAML AST, Jackson2, feature-specific exception handling | One owning parser/schema and no generic route behavior changes. |
| Data and persistence | Existing canonical codec publishes trusted sorted bytes | Freeze text and digest only. No persistence work in this Step. |

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision |
| --- | --- | --- | --- | --- |
| Draft-07 engine | victools, existing starter schema validators, approved networknt | Only networknt is an instance Schema validator | Approved gap | Admin-scoped artifact and required itu. |
| Input reader and node model | SnakeYAML2.6, Jackson2.21.7 | Effective classpath | Fit | Existing AST and pure JSON nodes. |
| Normalization and SHA | TenantIngressMaterialCodec | canonicalBytes and digest are public and shape independent | Fit | Reuse the shared format. |
| Protocol errors | ResultRecord and scoped advice | Exact exception response strategy already used for scope | Fit | Named new handler for only its feature type. |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Semantic DocumentBO, TenantBO, ProvisioningBO, Exception and Validator | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 2 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Single parser with limits and exact schema | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 3 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Defensively owned immutable records | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 4 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Named service/config/advice and qualified generated injection | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 5 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Existing Spring, SnakeYAML and JDK utilities | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 6 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Exact schema, Jackson2 nodes, unchanged dependency versions | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 7 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Existing environment settings untouched | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 9 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Visitor-style AST path and separate schema/freeze responsibilities | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 10 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | No date/time or business clock in synchronous parser | TEST-001 through TEST-005 | Step 1 | Planned |
| Rule 11 | §5 and §5.1 | Current Admin and approved adaptation | Step 1 ordered files | Existing Admin boundaries and zero persistence/CQE side effects | TEST-001 through TEST-005 | Step 1 | Planned |

### 4.9 Time semantics and conversion contract

Time contract: Not applicable

Reason: The document model contains only string identity values, names, flags, array facts and a digest. intake performs no temporal conversion or clock reads.

## 5. Change File Tree

| Operation | Exact path | Scope |
| --- | --- | --- |
| CREATE | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressDocumentValidatorTest.java` | DdcTenantIngressDocumentValidatorTest |
| MODIFY | `stellar-enclosure-tianshu-admin/pom.xml` | Admin Maven dependency list |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/resources/tenant-ingress/tenant-ingress.schema.json` | Phase 0 schema resource |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/common/DdcTenantIngressException.java` | DdcTenantIngressException |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressDocumentBO.java` | DdcTenantIngressDocumentBO, TenantBO, ProvisioningBO |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressSchemaConfiguration.java` | DdcTenantIngressSchemaConfiguration, ddcTenantIngressDraft07Schema |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressDocumentValidator.java` | DdcTenantIngressDocumentValidator.parse |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressExceptionAdvice.java` | DdcTenantIngressExceptionAdvice |
| CREATE | `docs/egon/plan/2026-12-02-02-20-tenant-ingress-phase3-intake.md` | Implementation and execution record |

## 6. Prerequisites, Constraints, and Plan Clarifications

- Validate exact classpath schema bytes against SHA-256 0c4e12a8c4a44d361c961001b8829649fffcbd38091b8661dc09300868582fbd. Resource retrieval is disabled and no caller-provided schemas or references are evaluated.
- Immutable public BO API is environment, domainSuffix, tenants, canonicalJson, digest. TenantBO is code, name, hostname, enabled, provisioning, applications. ProvisioningBO is mode, initialAdminSubject, identityTenantId. The unused provisioning field is null. input schema does not accept the unused key.
- Explicit safe v1 YAML profile rejects anchors and aliases entirely, including cyclic and expanding references. Duplicate and merge keys fail at any level. Code/hostname collisions may be reported before a schema defect when the same canonical binding would otherwise be ambiguous.
- An isolated source build uses committed baseline plus exact candidate files and the existing local repository. Respect other agents and the shared Git index. Existing Jackson3 artifacts already present on unrelated Boot paths retain their versions and scope.
- The existing codec Bean is conditional on Shoubing enabled and Servlet web context. The new Schema configuration reuses its codec class with a qualifier-only bean, preserving startup and generic type resolution in both profiles.
- Existing consumer validates accepted history, first create state, subject authority and retention after this parser. The parser need not supply SQL, Outbox or identity facts.

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Freeze tenant ingress intent through the approved Draft-07 boundary

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Dependencies: Authorized dependency addition and committed Admin baseline, using existing Shoubing Starter codec.
- Baseline state: Generic YAML config intake, no tenant ingress document BO or strict validation API.
- Observable outcome: A valid input provides immutable canonical document facts, while unsafe or conflicting input never proceeds.
- End state: Named injectable service, fixed Schema, approved Admin dependency, explicit typed error adapter and verification evidence.
- Test-first gate: Required. Run a behavior probe demonstrating that generic YAML accepts an invalid tenant document before adding the fixed validation entry, then run the real Schema and transport fixtures.
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001.
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 11.
- Ordered files:

#### File 1 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressDocumentValidatorTest.java`

- Purpose: DdcTenantIngressDocumentValidatorTest.
- Symbols: DdcTenantIngressDocumentValidatorTest.
- Repository evidence: Real byte-identical fixture and Draft-07 schema are needed. Existing Surefire and Spring Test already run Admin unit and contract tests.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Test exact parser, schema loader, dependency versions and feature advice.
- Input/output and state mapping: Use valid single-document YAML, negative structures and dangerous parse inputs. Assert immutable sorted facts, same canonical digest, safe named responses and fixed schema bytes.
- Error and edge behavior: Observe a behavioral RED against the current generic YAML intake before the new parser exists. Exercise byte/codepoint/depth, count and resolver boundaries and proof of blocked arbitrary retrieval.
- Required change: Test exact parser, schema loader, dependency versions and feature advice. Observe a behavioral RED against the current generic YAML intake before the new parser exists. Exercise byte/codepoint/depth, count and resolver boundaries and proof of blocked arbitrary retrieval.
- Standards impact: MC-TEST-001 and MC-VALID-001.
- Literal rule enforcement: Rule 2 single validated boundary. Rule 6 Jackson versions and input contract. Rule 11 Admin test.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/pom.xml`

- Purpose: Admin Maven dependency list.
- Symbols: Admin Maven dependency list.
- Repository evidence: Approved dependency note pins networknt 2.0.5 and its itu 1.14.0 transitive artifact. Existing Admin Jackson2 and SnakeYAML libraries are already resolved.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Add the one approved artifact with its two reviewed Jackson transitive exclusions.
- Input/output and state mapping: Verification uses actual dependency tree and real SchemaRegistry with existing Jackson2.21.7. Jackson3 already appears through unchanged Boot paths and receives no new edge.
- Error and edge behavior: Run offline with the existing local repository. Report incompatibility rather than upgrade or add libraries.
- Required change: Add the one approved artifact with its two reviewed Jackson transitive exclusions. Run offline with the existing local repository. Report incompatibility rather than upgrade or add libraries.
- Standards impact: MC-DEP-001 and MC-SCOPE-001.
- Literal rule enforcement: Rule 5 reuse existing tools. Rule 6 preserve Jackson versions. Rule 11 existing Admin module.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 3 — `CREATE stellar-enclosure-tianshu-admin/src/main/resources/tenant-ingress/tenant-ingress.schema.json`

- Purpose: Phase 0 schema resource.
- Symbols: Phase 0 schema resource.
- Repository evidence: The approved Phase 0 JSON artifact supplies every normative Schema keyword and records exact SHA-256.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Copy the schema byte for byte as a module classpath resource.
- Input/output and state mapping: Resource stays immutable and is loaded by checksum before compilation. No environment profile or downloaded Schema.
- Error and edge behavior: Unexpected or missing resource bytes fail as a server-side schema availability error.
- Required change: Copy the schema byte for byte as a module classpath resource. Unexpected or missing resource bytes fail as a server-side schema availability error.
- Standards impact: MC-MODEL-001, MC-CONFIG-001 and MC-TEST-001.
- Literal rule enforcement: Rule 6 strict schema JSON. Rule 11 existing module resources.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 4 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/common/DdcTenantIngressException.java`

- Purpose: DdcTenantIngressException.
- Symbols: DdcTenantIngressException.
- Repository evidence: The separate scope exception/advice already isolate authentication failures. Intake and workflow require stable feature-specific errors.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Add public constructor with status and bounded stable code, plus status and code accessors.
- Input/output and state mapping: Callers use HTTP 400/409/503 with safe protocol identifiers. This exception contains no document, parser location or authority details.
- Error and edge behavior: Reject unrecognized numeric statuses and invalid code formats. An error response exposes only a safe stable code.
- Required change: Add public constructor with status and bounded stable code, plus status and code accessors. Reject unrecognized numeric statuses and invalid code formats. An error response exposes only a safe stable code.
- Standards impact: MC-NAME-001 and MC-LOG-001.
- Literal rule enforcement: Rule 1 semantic exception name. Rule 11 existing Admin layering.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 5 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressDocumentBO.java`

- Purpose: DdcTenantIngressDocumentBO, TenantBO, ProvisioningBO.
- Symbols: DdcTenantIngressDocumentBO, TenantBO, ProvisioningBO.
- Repository evidence: Existing ingress material uses immutable value objects and string precision-safe IDs.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Add the frozen environment, domain suffix, ordered tenants, canonical JSON and digest API. TenantBO fields are code, name, hostname, enabled, provisioning and applications. ProvisioningBO fields are mode, initialAdminSubject and identityTenantId.
- Input/output and state mapping: Each list owns immutable copies. Only the applicable provisioning arm carries its subject or identity ID. unused member is null. No caller-visible mutable Jackson tree.
- Error and edge behavior: All structure and state checks occur at parse entry. Construction takes already typed values and defensively owns collection state.
- Required change: Add the frozen environment, domain suffix, ordered tenants, canonical JSON and digest API. TenantBO fields are code, name, hostname, enabled, provisioning and applications. ProvisioningBO fields are mode, initialAdminSubject and identityTenantId. All structure and state checks occur at parse entry. Construction takes already typed values and defensively owns collection state.
- Standards impact: MC-MODEL-001, MC-NAME-001 and MC-CONVERT-001.
- Literal rule enforcement: Rule 1 BO semantic role. Rule 3 immutable records. Rule 6 canonical protocol strings. Rule 11 existing model package.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 6 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressSchemaConfiguration.java`

- Purpose: DdcTenantIngressSchemaConfiguration, ddcTenantIngressDraft07Schema.
- Symbols: DdcTenantIngressSchemaConfiguration, ddcTenantIngressDraft07Schema.
- Repository evidence: The verified networknt 2.0.5 bytecode provides SpecificationVersion.DRAFT_7, getSchema(JsonNode) and a remote-fetch policy. The existing named Spring Jackson2 mapper is available.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Register a named compiled Schema and a qualifier-only input codec bean reusing the shared codec type. The shared Shoubing auto-configuration only provides its default codec when its servlet and enable conditions hold.
- Input/output and state mapping: Use the fixed local resource and verify its exact digest. Compile the tree with no external schema acquisition and sanitize integrity/unavailability errors.
- Error and edge behavior: The loader rejects arbitrary external resources and uses the built-in Draft-07 dialect. Missing, wrong or unreadable fixed bytes prevent a falsely usable validator.
- Required change: Register a named compiled Schema and a qualifier-only input codec bean reusing the shared codec type. The shared Shoubing auto-configuration only provides its default codec when its servlet and enable conditions hold. The loader rejects arbitrary external resources and uses the built-in Draft-07 dialect. Missing, wrong or unreadable fixed bytes prevent a falsely usable validator.
- Standards impact: MC-BEAN-001, MC-JSON-001 and MC-TEST-001.
- Literal rule enforcement: Rule 4 named Bean and safe diagnostics. Rule 6 Boot Jackson2. Rule 11 existing config layer.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 7 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressDocumentValidator.java`

- Purpose: DdcTenantIngressDocumentValidator.parse.
- Symbols: DdcTenantIngressDocumentValidator.parse.
- Repository evidence: SnakeYAML 2.6 supplies bounded compose AST. TenantIngressMaterialCodec already canonicalizes immutable JSON facts and supplies SHA-256.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Add the sole owner parse boundary using the compiled fixed schema and an explicit node conversion. Freeze input facts and sorted arrays in the BO.
- Input/output and state mapping: Validate UTF-8 bytes before parsing, bind one document with max depth 20, reject aliases/anchors, duplicate or merge keys, non-text mapping keys and unsafe tags. Call the Draft-07 instance validator once. Detect duplicate code or normalized host/auth-host collisions and reject auth-prefixed code. Require exact derived hostname, valid positive BIGINT textual IDs and canonical field values.
- Error and edge behavior: Structural or lexical invalidity is 400, collisions are 409, missing schema execution is 503. A malformed payload cannot drive IO. Earlier accepted history, authorization and workflow are outside this service.
- Required change: Add the sole owner parse boundary using the compiled fixed schema and an explicit node conversion. Freeze input facts and sorted arrays in the BO. Structural or lexical invalidity is 400, collisions are 409, missing schema execution is 503. A malformed payload cannot drive IO. Earlier accepted history, authorization and workflow are outside this service.
- Standards impact: MC-VALID-001, MC-MODEL-001, MC-JSON-001, MC-CONVERT-001 and MC-PATTERN-001.
- Literal rule enforcement: Rule 2 one input contract. Rule 3 immutable BO. Rule 4 named bean and constructor injection. Rule 5 existing parser. Rule 6 Jackson tree. Rule 9 AST pipeline. Rule 11 existing service.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 8 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressExceptionAdvice.java`

- Purpose: DdcTenantIngressExceptionAdvice.
- Symbols: DdcTenantIngressExceptionAdvice.
- Repository evidence: Existing scope advice and ResultRecord establish named feature-specific response envelopes.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Add response handler only for DdcTenantIngressException, with no-store and stable status/code.
- Input/output and state mapping: HTTP 400/409/503 maps to the existing JSON result envelope and generic safe message.
- Error and edge behavior: Never match generic IllegalArgumentException or older service error contracts.
- Required change: Add response handler only for DdcTenantIngressException, with no-store and stable status/code. Never match generic IllegalArgumentException or older service error contracts.
- Standards impact: MC-BEAN-001, MC-LOG-001 and MC-JSON-001.
- Literal rule enforcement: Rule 4 named advice and safe logs. Rule 6 existing ResultRecord. Rule 11 existing config layer.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

#### File 9 — `CREATE docs/egon/plan/2026-12-02-02-20-tenant-ingress-phase3-intake.md`

- Purpose: Implementation and execution record.
- Symbols: Implementation and execution record.
- Repository evidence: Parent delegated one isolated Admin intake step and approved the dependency selection.
- Dependencies and consumers: The target class or resource is part of the Admin intake sequence and consumed by parser tests or the parent workflow where applicable.
- Why now: This file establishes its boundary or contributes evidence following the preceding Stage prerequisites.
- Contract/signature changes: Record release scope, exact files, RED/GREEN, resolved classpath, audit and later integration boundaries.
- Input/output and state mapping: No source modification to Phase 0 or parent-owned workflow, repository, security scope or DDL.
- Error and edge behavior: Retain the known baseline and exact commit boundaries in a shared repository.
- Required change: Record release scope, exact files, RED/GREEN, resolved classpath, audit and later integration boundaries. Retain the known baseline and exact commit boundaries in a shared repository.
- Standards impact: MC-SCOPE-001 and MC-TEST-001.
- Literal rule enforcement: Rule 11 independent owner scope.
- Verification contribution: TEST-001 through TEST-005 where applicable.
- After this file: Its named boundary or scoped evidence is available to the next ordered candidate file.

- Validation working directory: Tianshu repository or a byte-identical isolated candidate rooted at committed baseline.
- Verification command: `JAVA_HOME=/opt/homebrew/opt/openjdk@25 mvn -B -o -Dmaven.repo.local=/Users/mario/maven/repository -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressDocumentValidatorTest,DdcYamlConfigValidatorTest,DdcConfigServiceTest,DdcGlobalExceptionHandlerTest,DdcTenantIngressLeaseServiceTest,DdcTenantIngressHttpTest,DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test`. Run the repository Maven Dependency Plugin tree offline for the Admin and print the same runtime jar paths from Surefire. Check scoped Git diff whitespace and frozen SHA-256.
- Expected result: Structural, unsafe YAML, local conflict, numeric bounds, deterministic material, error shape and actual dependency compatibility assertions pass.
- Failure returns to: Owning path, parser evidence or exact Maven configuration. Restore approved compatibility before claiming delivery.
- Completion criteria: Strict plan verification, targeted tests, dependency convergence, complete Manual/Literal checks and audited exact scope.
- Rollback: Revert this exact local commit if required. No managed database action is part of this Step.
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressDocumentValidatorTest.java`, `stellar-enclosure-tianshu-admin/pom.xml`, `stellar-enclosure-tianshu-admin/src/main/resources/tenant-ingress/tenant-ingress.schema.json`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/common/DdcTenantIngressException.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressDocumentBO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressSchemaConfiguration.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressDocumentValidator.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressExceptionAdvice.java`, `docs/egon/plan/2026-12-02-02-20-tenant-ingress-phase3-intake.md`.

- Commit: `feat(ingress): validate and freeze tenant ingress documents`.

## 8. Test, Validation, and Quality Gates

| Test | Required evidence |
| --- | --- |
| TEST-001 | Valid frozen schema and no arbitrary resolver access. Required, type, const, oneOf, not, additionalProperties, patterns, uniqueItems, contains and cardinality are exercised. |
| TEST-002 | UTF-8 byte ceiling, Unicode limits, explicit scalar types, multiple documents, duplicate/merge keys, aliases or cycles, unknown tags, depth and count limits. |
| TEST-003 | Duplicate codes, normalized and derived host collisions, auth-prefix conflict, exact host mismatch and signed BIGINT bound. |
| TEST-004 | Canonical order and semantic equality of reordered safe input, immutable lists, exact string subject and identity. |
| TEST-005 | Dependency versions from real classpath, stable feature error response, checksum, strict Plan and targeted Git scope. |

## 9. Migration, Compatibility, Rollout, and Rollback

No database migration, credential, deployed config or published artifact applies here. The only new artifact coordinates are networknt and its approved itu dependency. Jackson2 and previously present Jackson3 paths retain existing versions.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Step | Check |
| --- | --- | --- |
| PLAN-REQ-001 | 1 | TEST-001 and TEST-002 |
| PLAN-REQ-002 | 1 | TEST-002 and TEST-003 |
| PLAN-REQ-003 | 1 | TEST-004 |
| PLAN-REQ-004 | 1 | TEST-005 |

## 11. Risks, Blockers, and User Decisions

| Item | Owner | Impact | Response | Status |
| --- | --- | --- | --- | --- |
| Jackson compatibility | Intake | Runtime classpath must match approved versions | Compile and exercise the real engine | Authorized gate |
| Prior accepted revision and provisioning authority | Orchestrator | Parser does not establish historical or owner facts | Parent workflow tests and Phase 4 runtime | Independently owned |

## 12. Review and Acceptance

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Existing Admin layers | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-REUSE-001 | Applicable | PASS | SnakeYAML, codec and Boot mapper | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-DEP-001 | Applicable | PASS | Approved two artifact resolution | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-NAME-001 | Applicable | PASS | Semantic typed BO and validator | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-VALID-001 | Applicable | PASS | Fixed schema and bounded AST boundary | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-MODEL-001 | Applicable | PASS | Defensive immutable lists and string identifiers | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-CONVERT-001 | Not applicable | N/A | Protocol tree constructs immutable facts directly without mutable PO or independent Converter | Mapped to Step 1 scope and validation | No applicable conversion or time boundary |
| MC-LOG-001 | Applicable | PASS | Stable codes and no document contents | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-BEAN-001 | Applicable | PASS | Named configuration, schema and validator with explicit injection | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-UTIL-001 | Applicable | PASS | JDK and available parser components | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-JSON-001 | Applicable | PASS | Frozen byte-equivalent resource and canonical codec | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-TIME-001 | Not applicable | N/A | No dated or timed facts | Mapped to Step 1 scope and validation | No applicable conversion or time boundary |
| MC-CONFIG-001 | Applicable | PASS | No environment YAML changes | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-PATTERN-001 | Applicable | PASS | Clear parser, validator and canonicalizer steps | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-SCOPE-001 | Applicable | PASS | Admin-only inventory and approved dependency | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-TEST-001 | Applicable | PASS | Exact focused fixtures | Mapped to Step 1 scope and validation | Recheck with local candidate |
| MC-BLOCKER-001 | Applicable | PASS | Independent integration and local evidence planned | Mapped to Step 1 scope and validation | Recheck with local candidate |

### 12.6 Final verdict

PASS — Ready for user review

## 13. Execution evidence

The coordinating owner approved this exact nine-file Step and the original BO and service API. The BO and feature exception were supplied to the parent as compile-facing contracts while baseline RED was in progress. No new parser, Schema engine or production behavior was used in that experiment.

The baseline generic DdcYamlConfigValidator accepted a tenant ingress document with an unsupported root field and an empty tenant list. The isolated Maven behavior probe failed with “Expecting code to raise a throwable”, with one test and no compile or environment error. On the candidate, the same document was rejected by the fixed Draft-07 engine. The final Java 25 offline test command in Step 1 passed **72 tests, zero failures, errors or skips**, including 26 new intake test cases, generic YAML/config/error handling and the existing ingress lease, scope and HTTP suites. Admin dependency startup was exercised with and without the optional Shoubing codec bean.

The real validator is networknt 2.0.5 using the classpath Jackson databind and YAML 2.21.7. Surefire exercised the exact SnakeYAML 2.6 and itu 1.14.0 artifacts. Offline Maven Dependency Plugin 3.10.0 compared the complete effective coordinate sets for committed baseline 6bd91ea and the candidate. The only additions are networknt 2.0.5 and itu 1.14.0. The filtered verbose Jackson/YAML dependency tree retains the prior versions and edges, including the existing Jackson 3.1.7 paths. The fixed Schema copy matched the Phase 0 artifact by cmp and SHA-256. A real compiled registry rejected HTTPS, filesystem and other classpath resource requests before resolution.

Implementation refinement retained the approved Schema and scope. The new parser's qualifier-only MaterialCodec factory uses the existing codec class and leaves existing default type resolution intact when the Shoubing servlet auto-configuration is present. SafeConstructor is explicit even though the code only composes nodes. These choices keep the parser configuration independent of the HTTP Shoubing starter while retaining the same canonical JSON format.

### 13.1 Requirement conformance

| Requirement | Status | Evidence |
| --- | --- | --- |
| PLAN-REQ-001 | Satisfied | Byte-identical frozen resource, real Draft-07 dialect, malicious URI refusal and comprehensive structural, UTF-8, tag, alias and shape assertions. |
| PLAN-REQ-002 | Satisfied | Exact canonical host, 409 duplicate and cross-Host collisions, 400 ordinary invalid inputs, and textual signed BIGINT range checks. |
| PLAN-REQ-003 | Satisfied | Typed proven immutable lists and exact subject/identity pairs. Reordered YAML produces identical canonical JSON and digest. Literal placeholders remain literal content. |
| PLAN-REQ-004 | Satisfied | Approved Admin POM change only, complete dependency-tree comparison, unchanged watched paths and real runtime jar versions. |

### 13.2 Execution Manual Checks

| Check | Applicability | Result | Evidence |
| --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Existing Admin model, service and config owners, with no extra layering. |
| MC-REUSE-001 | Applicable | PASS | Existing dependency gap established. Existing SnakeYAML, Jackson2, TenantIngressMaterialCodec and ResultRecord reused. |
| MC-DEP-001 | Applicable | PASS | Approved coordinates and actual full Maven dependency delta verified offline. |
| MC-NAME-001 | Applicable | PASS | DocumentBO, TenantBO, ProvisioningBO, qualified Validator and feature-specific Advice names. |
| MC-VALID-001 | Applicable | PASS | One YAML/Schema boundary and explicit local invariants. Structural and malicious input fixtures passed. |
| MC-MODEL-001 | Applicable | PASS | Immutable typed records and defensive application/tenant lists. Existing storage models were outside the change. |
| MC-CONVERT-001 | Not applicable | N/A | Explicit YAML protocol tree decoding directly constructs immutable input facts. No domain entity mapper or converter was added. |
| MC-LOG-001 | Applicable | PASS | Sanitized feature codes and exception family only. Input YAML and resolver details stay out of error responses and logs. |
| MC-BEAN-001 | Applicable | PASS | Named configuration, Schema, codec, advice and validator. The explicit Autowired constructor and qualifier-only codec were verified with the presence and absence of the existing default codec. |
| MC-UTIL-001 | Applicable | PASS | Existing Spring, JDK, YAML and canonical utility reuse. |
| MC-JSON-001 | Applicable | PASS | Byte-exact Schema, strict JSON nodes, safe response shape and actual Jackson2 version checks. |
| MC-TIME-001 | Not applicable | N/A | Neither schema nor intake uses dated fields, business zones or clocks. |
| MC-CONFIG-001 | Applicable | PASS | Environment YAML key sets remain unchanged. Fixed local Schema and codec wiring have no profile fork. |
| MC-PATTERN-001 | Applicable | PASS | Deterministic AST traversal, Schema validation and freeze pipeline, with independent local collision checks. |
| MC-SCOPE-001 | Applicable | PASS | The candidate and staged change matched the nine exact owned paths. |
| MC-TEST-001 | Applicable | PASS | Actual behavior RED, 72 GREEN tests, dependency tree and byte/checksum results. |
| MC-BLOCKER-001 | Applicable | PASS | All local checks are closed. History, persistence, and workflow are independently owned. |

### 13.3 Execution Literal Rule Checks

| Rule | Applicability | Result | Evidence |
| --- | --- | --- | --- |
| Rule 1 | Applicable | PASS | Semantic names for dedicated payloads and Spring behaviors. |
| Rule 2 | Applicable | PASS | One compiled structural validator on a bounded type-preserving input, with local domain facts checked once. |
| Rule 3 | Applicable | PASS | Deep immutable values and precise scalar mappings, with no mutable entity or converter. |
| Rule 4 | Applicable | PASS | Named beans and advice, generated explicitly annotated injection and allowlisted error logging. |
| Rule 5 | Applicable | PASS | Standard Java and existing parser/utilities. The only new engine dependency follows the explicit approval. |
| Rule 6 | Applicable | PASS | Exact Jackson2 version loaded, Schema tree parsed from fixed bytes and ResultRecord retained. |
| Rule 7 | Applicable | PASS | No environment YAML changes or per-environment parser keys. |
| Rule 9 | Applicable | PASS | AST node dispatch, fixed Schema and canonicalizer remain distinct and tested. |
| Rule 10 | Not applicable | N/A | No document time values or clock interactions exist. |
| Rule 11 | Applicable | PASS | Existing traditional Admin boundaries and a pure read/derive input command, with no change to repository or event transport. |

The isolated build and dependency-tree source copies were disposed of. Local delivery uses the containing Step commit. Historical workflow acceptance, PostgreSQL and deployed integration are covered by their respective owner Steps.
