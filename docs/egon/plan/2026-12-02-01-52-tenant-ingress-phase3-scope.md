# Phase 3 tenant-ingress controlled-scope implementation

| Field | Value |
| --- | --- |
| Document | 2026-12-02-01-52-tenant-ingress-phase3-scope.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 01:52 PST |
| Updated | 2026-12-02 02:19 PST |
| Owner | Tianshu Admin scope implementation |
| Repository | tianshu-service |
| Scope | Always-on ingress control authorization and existing config, metadata, cache and task paths |
| Source Requirement | Approved Phase 3 implementation; scope assignment by the parent agent |
| Baseline Revision | dev at 7c970dd4aee4ad3ff86894c2a895536b72729b7f; untracked dependency review belongs to the parent |
| Implements Spec | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1/2 交付已批准；当前用户明确授权 Phase 3 源码与隔离 PostgreSQL 开发验证 |
| Spec Revision | platform-deploy a3552f9 plus approved Phase 3 clarification, source blob 62382eae2cf477a1224252ca670cc22f464f0ccb |
| Effective Specs | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Depends On Plans | None |
| Supersedes | None |
| Superseded By | None |
| Related Plans | None |

## 1. Summary

Implement the dedicated Phase 3 authorization boundary as one atomic, independently verified local commit across the existing Tianshu Admin read and command paths.

## 2. Target Spec and Effective Design

### 2.1 Primary target

[Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) §5, §5.1 and §7 T08. Phase 3 execution has explicit user authorization. The effective contract includes the Phase 3 approval and subsection 5.1 clarifications. This Review header is the file-structure state.

### 2.2 Effective Spec set

| Role | Spec/link | Status/revision | Effective sections | Why included |
| --- | --- | --- | --- | --- |
| Primary | [Tenant ingress contract](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) | Approved Phase 3 contract and clarification at the recorded source blob | §5, §5.1 and §7 T08 | Frozen control document scope and enforcement requirements |

### 2.3 Superseded or excluded content

The parent Step owns schema intake, authoritative bootstrap, desired revision persistence, provisioning, Outbox and workflow dispatch. Phase 4 publisher, deployment, existing candidate and overlays are outside this scope.

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5, §5.1 and §7 T08 | Verify owner identity, mapped data tenant, actor, and action-specific permission | Real owner succeeds, ordinary identity or missing/mismatched context fails | Protected Tianshu Admin configuration and metadata boundaries |
| PLAN-REQ-002 | §5, §5.1 and §7 T08 | Identify and freeze the reserved scope and prohibit metadata edit or document deletion | Delete by either selector and app/namespace/binding changes are denied | Protected Tianshu Admin configuration and metadata boundaries |
| PLAN-REQ-003 | §5, §5.1 and §7 T08 | Filter reserved rows before page and count | Equivalent mapped WHERE predicates for page and count plus list and ID non-disclosure | Protected Tianshu Admin configuration and metadata boundaries |
| PLAN-REQ-004 | §5, §5.1 and §7 T08 | Close parallel config, publish, replay, task, Java facade, cache and workload paths | No reserved data or write reaches the alternate path without the intended authority | Protected Tianshu Admin configuration and metadata boundaries |

The PLAN-REQ identifiers are trace aliases for the explicitly approved scope boundaries.

## 4. Implementation Strategy and Dependency Order

### 4.1 Ordered strategy

Write entry-point regressions, confirm behavior fails on the baseline, add the immutable tuple and authority policy, wire query exclusions then guard callers. Update tests and explicit Spring imports before the GREEN pass.

### 4.2 Test-first strategy

First use existing entry methods for RED. Observe the generic path accepting or querying reserved scope with ordinary credentials. Add native and MyBatis statement verification during the GREEN cycle when the new scope parameter exists.

### 4.3 Sequential and parallel boundaries

| Step | Depends on | May run in parallel with | Must not overlap with | Reason |
| --- | --- | --- | --- | --- |
| Step 1 | Phase 2 baseline commit | Independent parent-owned schema and identity work | Parent changes in DdcConfigService and DdcPublishService, or concurrent build in the same target directories | Shared classes and Maven outputs |

### 4.4 Commit boundaries

One atomic commit covers both authorization and every list/detail/write boundary so the change has an internally consistent security posture.

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| Central access policy | Required by §5 | Config and task direct services bypass HTTP authorization | Reuse Spring RBAC principal, DdcTenantRegistry and MDC | One shared policy and immutable tuple | Implement |
| Query filter | Required by §5 | Existing named list/page/count MyBatis statements | Add one bound exclusion in shared SQL fragments | No schema or new API | Implement |
| Reserved metadata binding | Required by §5 | Visible namespaces are independent from physical config key | Identify policy by stable key and separately guard metadata mutation | Three current metadata services | Implement |
| Machine delivery | Required isolation | Cache and snapshot services read content directly | Exit before content access when reserved | No new infrastructure | Implement |

No fetch-then-forward interface, caller-supplied owner, speculative cache or persistence layer is needed.

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Compile/runtime prerequisites | Produces | Consumers/unblocks | Owning Step |
| --- | --- | --- | --- | --- | --- | --- |
| Authority and canonical tuple | PLAN-REQ-001, PLAN-REQ-002 | Ordinary user can preview/open reserved persisted scope | Existing auth and registry APIs | Named policy and SQL context | Config/publish guards and filters | Step 1 |
| Query isolation | PLAN-REQ-003 | Reserved tuple appears in pre-existing mapped queries | Policy and scope VO | Page/list/count filtered queries | Read use cases | Step 1 |
| Command and parallel isolation | PLAN-REQ-002, PLAN-REQ-004 | Generic cache and publish/task operations can read/write reserved data | Policy and scoped mappers | Protected service paths | Parent conditional workflow wiring | Step 1 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| ARCH | Traditional Controller → Service → Repository → Egon Mapper layout remains the owning path. | §5 | Preserve established owner and contract | Step 1; MC-ARCH-001 |
| REUSE | Reuse Rbac3UserDetails, DdcTenantRegistry, Egon current-tenant routing and existing query DTOs. | §5 | Preserve established owner and contract | Step 1; MC-REUSE-001 |
| MODEL | The query scope and configuration properties are immutable values, consistent with the effective record rule. | §5 | Preserve established owner and contract | Step 1; MC-MODEL-001 |
| VALID | Existing validators own payload shape. RBAC and metadata identity are stateful policy checks. | §5 | Preserve established owner and contract | Step 1; MC-VALID-001 |
| BEAN | Use final constructor dependencies, explicit Autowired and stable names; see Admin scan and operator imports. | §5 | Preserve established owner and contract | Step 1; MC-BEAN-001 |
| CONFIG | The single defaulted property is available at the binding boundary in every Spring profile. | §5 | Preserve established owner and contract | Step 1; MC-CONFIG-001 |
| PATTERN | One policy for capability and stable scope, with direct use-case integration and no extra dispatch layer. | §5 | Preserve established owner and contract | Step 1; MC-PATTERN-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| Trusted tenant and role | Spring Security, Tianquan starter, registry | Rbac3UserDetails.hasPermission and DdcTenantRegistry.resolveUserContext | Existing identity/data mapping is sufficient | Reuse | Policy only | Step 1; MC-REUSE-001 |
| Scoped query | Egon MP starter, MyBatis | DdcConfigItemMapper.SearchWhere and DdcPublishTaskMapper.SearchWhere | Bind an optional reserved tuple | Reuse | Named query changes only | Step 1; MC-DEP-001 |
| Permission catalog | PermissionDefinition and PermissionMessage | DdcPermissionCodes | Existing Java producer owns definitions | Reuse | Three code definitions | Step 1; MC-REUSE-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §5 | New policy, immutable scope VO and control properties have exact roles and match the source tree. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-NAME-001 | Step 1 | PASS |
| Rule 2 | §5 | Existing validators own payload shape. RBAC and metadata identity are stateful policy checks. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-VALID-001 | Step 1 | PASS |
| Rule 3 | §5 | The query scope and configuration properties are immutable values, consistent with the effective record rule. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-MODEL-001 | Step 1 | PASS |
| Rule 4 | §5 | Use final constructor dependencies, explicit Autowired and stable names; see Admin scan and operator imports. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-BEAN-001 | Step 1 | PASS |
| Rule 5 | §5 | Use existing Spring Security and JDK only for authorization helpers. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-UTIL-001 | Step 1 | PASS |
| Rule 6 | §5 | No API JSON model, manifest schema or Jackson mapping changes. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-JSON-001 | Step 1 | PASS |
| Rule 7 | §5 | The single defaulted property is available at the binding boundary in every Spring profile. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-CONFIG-001 | Step 1 | PASS |
| Rule 9 | §5 | One policy for capability and stable scope, with direct use-case integration and no extra dispatch layer. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-PATTERN-001 | Step 1 | PASS |
| Rule 10 | §5 | Existing publish clocks and metadata timestamps remain unchanged. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-TIME-001 | Step 1 | PASS |
| Rule 11 | §5 | Traditional Controller → Service → Repository → Egon Mapper layout remains the owning path. | §7 ordered paths | Enforce effective contract at its owning boundary | MC-ARCH-001 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Not applicable

Reason: All existing timestamps, durations, delivery validity and clocks remain outside the changed authorization and paging predicate semantics.

## 5. Change File Tree

- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/permission/PermissionProducerCoverageTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressConfigController.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressLeaseController.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcConfigControllerTest.java`
- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeTestFixture.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressScopeExceptionAdvice.java`
- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeIsolationTest.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/vo/DdcTenantIngressScopeVO.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressControlProperties.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/permission/DdcPermissionCodes.java`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressAccessPolicy.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcConfigItemMapper.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcConfigItemMapper.xml`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcConfigItemRepository.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcConfigItemRepositoryImpl.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcPublishTaskMapper.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcPublishTaskMapper.xml`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcPublishTaskRepository.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcPublishTaskRepositoryImpl.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcAppMapper.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcAppMapper.xml`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcAppRepository.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcAppRepositoryImpl.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceMapper.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceMapper.xml`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceRepository.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceRepositoryImpl.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceEnvAppBindingMapper.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceEnvAppBindingMapper.xml`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceEnvAppBindingRepository.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceEnvAppBindingRepositoryImpl.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcConfigController.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/cache/DdcCacheService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigSnapshotService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcAppService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcEnvService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryService.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacade.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/bootstrap/TianshuInitialConfigOperator.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcAppControllerTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishPreparationTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacadeTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryServiceTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcServiceObservationRepositoryTest.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcConfigDeliveryPersistenceIT.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcOperationLogCutoverIT.java`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/IsolatedTianshuCatalogProvisioningIT.java`
- MODIFY `docs/egon/plan/2026-12-02-01-52-tenant-ingress-phase3-scope.md`

| Operation | Path | Current evidence/symbol | Final symbols/state | Responsibility | Step | Requirements | Validation owner |
| --- | --- | --- | --- | --- | --- | --- | --- |
| CREATE | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeIsolationTest.java` | Existing config command, task and metadata service fixtures use tenant MDC and Mockito. Rbac3UserDetails accepts an identity bound to its permission snapshot. | Reserved-policy authorization, scope immutability, replay denial, machine exclusions and pre-pagination SQL regression tests | Start with existing entry points and an authenticated ordinary principal. Add owner and wrong-tenant cases with real RBAC principals and MyBatis bound SQL for page and count. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/vo/DdcTenantIngressScopeVO.java` | Config rows have biz/env/app/config_key and task rows have the same scope. Binding metadata is separate. | Immutable canonical tuple for SQL query filters | Bind one exact application configuration and metadata tuple to the existing MyBatis queries. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressControlProperties.java` | DdcTenantRegistry already resolves identity tenants to enabled unique data-tenant bindings. | Validated control-owner identity property with the contract default | Parameterize the approved control owner uniformly in every profile and resolve the data tenant through the registry. | Step 1 | PLAN-REQ-001 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/permission/DdcPermissionCodes.java` | PermissionDefinition and PermissionMessage annotate the existing Java permission code producer. | TENANT_INGRESS_READ, TENANT_INGRESS_WRITE and TENANT_INGRESS_PUBLISH definitions and localized labels | Register the three dedicated codes through the existing producer without assigning roles. | Step 1 | PLAN-REQ-001 | Tianshu Admin scope |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressAccessPolicy.java` | DdcTenantContextFilter resolves trusted user actor and tenant into MDC. DdcI18nScopeValidator checks actual Rbac3UserDetails snapshot permissions. | Named always-on policy with canonical scope predicates, capability checks and metadata/machine denial | Verify an authenticated RBAC principal, the configured identity tenant, its registry-resolved data tenant, the matching MDC tenant and actor, and the requested dedicated permission. Identify persisted rows without the visibility binding. | Step 1 | PLAN-REQ-001, PLAN-REQ-002 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcConfigItemMapper.java` | The Mapper already has scoped named page and count statements. | Existing statements accept the optional reserved-scope VO as a bind parameter. | Match the reserved config key plus exact business, environment and application. Pass the same scope to all matching read statements. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcConfigItemMapper.xml` | Existing WHERE fragments feed page and count, and list where applicable. | Protected row predicate before the order/limit/offset, with identical count semantics. | Match the reserved config key plus exact business, environment and application. Apply the predicate before pagination without changing tenant, active-row or ordering semantics. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcConfigItemRepository.java` | The internal repository contract already exposes list/page queries. | Explicit searchVisible or findAllVisible methods alongside existing internal calls. | Match the reserved config key plus exact business, environment and application. Allow the owning service to supply reserved-scope exclusion through the existing repository layer. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcConfigItemRepositoryImpl.java` | The Egon repository resolves the current data tenant and binds PageQuery offset and size. | Identical scope exclusion in row and count calls. | Match the reserved config key plus exact business, environment and application. Keep current permission-independent internal callers available and use the scoped overload on protected service paths. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcPublishTaskMapper.java` | The Mapper already has scoped named page and count statements. | Existing statements accept the optional reserved-scope VO as a bind parameter. | Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Pass the same scope to all matching read statements. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcPublishTaskMapper.xml` | Existing WHERE fragments feed page and count, and list where applicable. | Protected row predicate before the order/limit/offset, with identical count semantics. | Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Apply the predicate before pagination without changing tenant, active-row or ordering semantics. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcPublishTaskRepository.java` | The internal repository contract already exposes list/page queries. | Explicit searchVisible or findAllVisible methods alongside existing internal calls. | Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Allow the owning service to supply reserved-scope exclusion through the existing repository layer. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcPublishTaskRepositoryImpl.java` | The Egon repository resolves the current data tenant and binds PageQuery offset and size. | Identical scope exclusion in row and count calls. | Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Keep current permission-independent internal callers available and use the scoped overload on protected service paths. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcAppMapper.java` | The Mapper already has scoped named page and count statements. | Existing statements accept the optional reserved-scope VO as a bind parameter. | Match the reserved business application in metadata pages. Pass the same scope to all matching read statements. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcAppMapper.xml` | Existing WHERE fragments feed page and count, and list where applicable. | Protected row predicate before the order/limit/offset, with identical count semantics. | Match the reserved business application in metadata pages. Apply the predicate before pagination without changing tenant, active-row or ordering semantics. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcAppRepository.java` | The internal repository contract already exposes list/page queries. | Explicit searchVisible or findAllVisible methods alongside existing internal calls. | Match the reserved business application in metadata pages. Allow the owning service to supply reserved-scope exclusion through the existing repository layer. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcAppRepositoryImpl.java` | The Egon repository resolves the current data tenant and binds PageQuery offset and size. | Identical scope exclusion in row and count calls. | Match the reserved business application in metadata pages. Keep current permission-independent internal callers available and use the scoped overload on protected service paths. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceMapper.java` | The Mapper already has scoped named page and count statements. | Existing statements accept the optional reserved-scope VO as a bind parameter. | Match the reserved business namespace in metadata pages. Pass the same scope to all matching read statements. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceMapper.xml` | Existing WHERE fragments feed page and count, and list where applicable. | Protected row predicate before the order/limit/offset, with identical count semantics. | Match the reserved business namespace in metadata pages. Apply the predicate before pagination without changing tenant, active-row or ordering semantics. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceRepository.java` | The internal repository contract already exposes list/page queries. | Explicit searchVisible or findAllVisible methods alongside existing internal calls. | Match the reserved business namespace in metadata pages. Allow the owning service to supply reserved-scope exclusion through the existing repository layer. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceRepositoryImpl.java` | The Egon repository resolves the current data tenant and binds PageQuery offset and size. | Identical scope exclusion in row and count calls. | Match the reserved business namespace in metadata pages. Keep current permission-independent internal callers available and use the scoped overload on protected service paths. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceEnvAppBindingMapper.java` | The Mapper already has scoped named page and count statements. | Existing statements accept the optional reserved-scope VO as a bind parameter. | Match either reserved endpoint in joined binding pages and counts. Pass the same scope to all matching read statements. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceEnvAppBindingMapper.xml` | Existing WHERE fragments feed page and count, and list where applicable. | Protected row predicate before the order/limit/offset, with identical count semantics. | Match either reserved endpoint in joined binding pages and counts. Apply the predicate before pagination without changing tenant, active-row or ordering semantics. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceEnvAppBindingRepository.java` | The internal repository contract already exposes list/page queries. | Explicit searchVisible or findAllVisible methods alongside existing internal calls. | Match either reserved endpoint in joined binding pages and counts. Allow the owning service to supply reserved-scope exclusion through the existing repository layer. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceEnvAppBindingRepositoryImpl.java` | The Egon repository resolves the current data tenant and binds PageQuery offset and size. | Identical scope exclusion in row and count calls. | Match either reserved endpoint in joined binding pages and counts. Keep current permission-independent internal callers available and use the scoped overload on protected service paths. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigService.java` | Config get/find/history and writes share repository methods. Namespace membership is only projected for visibility. | Guard preview, create, upsert, update, rollback, get, find, versions, pageVersions, list/page and both deletes. Deny generic runtime pull. | Use request scope before lookups where it is authoritative and use persisted scope on ID-based actions. Forbid reserved deletion outright. Keep regular CQE writes and version transaction behavior. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishService.java` | Native publish validates and can recover a committed task after RuntimeException. Retry locks the task after a scoped config lock. | Guard publish by persisted ID, direct publish, committed replay and retry. | Require the PUBLISH capability before entering uncertain-outcome recovery and before committed replay response. Guard the actual locked config or task. Leave acceptance and dispatcher algorithms for the integration Step. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcConfigController.java` | Publish reads the draft via configService.get only to hydrate scope from the path ID. | Use publishById to enforce PUBLISH without requiring separate READ or exposing stored plaintext. | Keep the same annotated API and path ID. Delegate scope hydration to the publication entry service. | Step 1 | PLAN-REQ-001, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryService.java` | Raw page and projected queries currently trust the repository tenant filter. | Apply scope exclusion in page and list; guard detail before projection. | Pass the same optional exclusion to page/count and list. Verify dedicated READ before projecting a reserved task or performing historical/native evidence lookup. | Step 1 | PLAN-REQ-001, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/cache/DdcCacheService.java` | Rebuild writes current content to Redis and check/page return both Redis and database plaintext. | Reject canonical reserved runtime cache scope before I/O. | Restrict plaintext cache APIs to regular runtime configuration and leave other cache calls unchanged. | Step 1 | PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigSnapshotService.java` | Native workload chooses scope before reading the published item and version. | Reject canonical reserved workload scope before binding, repository read or snapshot generation. | Keep the native not-published response and prevent the control document from entering runtime snapshots or receipt reads. | Step 1 | PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcAppService.java` | App code is unique within data tenant and updates target a persisted public ID. | Protect reserved app creation, update, enable/disable and deletion. Filter reads and SQL pages. | Check stable app identity before all mutations and filter direct reads/list/page. Reserve app-code creation to prevent a same-tenant metadata collision. | Step 1 | PLAN-REQ-002, PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceService.java` | Namespace metadata has a persisted business and namespace code and the namespace export uses this page. | Protect and filter reserved namespace metadata and export. | Prevent ordinary mutations and apply exclusion to list, detail and page paths including the export caller. | Step 1 | PLAN-REQ-002, PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingService.java` | Joined binding reads provide current app and namespace identities; updates can point at new endpoints. | Protect existing and requested reserved binding endpoints and hide them from unprivileged list/page/visibility. | Check both endpoints on every binding mutation, including retargeting, and filter eligible reads before projection. | Step 1 | PLAN-REQ-002, PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcEnvService.java` | Scoped environment page queries bindings directly; scoped list delegates to binding visibility. | Skip the exact reserved namespace environment page for readers without dedicated permission. | Protect the scoped metadata selector while keeping shared environment metadata and unscoped queries available. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryService.java` | Read-only logical catalog uses the repository directly for by-ID and list application reads. | Hide the reserved metadata application without matching owner READ. | Apply the same reserved application visibility boundary before conversion and parent lookup. | Step 1 | PLAN-REQ-003 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacade.java` | Config delegates to guarded services, but task detail reads repository tasks and acknowledgements directly. | Guard direct Java task details and distinguish read and command results. | Require owner READ before direct task/ack reads and retain authorized PUBLISH command response projection. | Step 1 | PLAN-REQ-001, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/bootstrap/TianshuInitialConfigOperator.java` | Explicit OperatorApplication imports config/publish services for regular initial YAML and binds a SYSTEM actor. | Import the always-on policy with explicit assembly support. | Preserve regular operator behavior while making it subject to the same reserved document gate. | Step 1 | PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcAppControllerTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingServiceTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigServiceTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishPreparationTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryServiceTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacadeTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryServiceTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcServiceObservationRepositoryTest.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcConfigDeliveryPersistenceIT.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcOperationLogCutoverIT.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/IsolatedTianshuCatalogProvisioningIT.java` | Existing test constructs a touched service or imports it directly in a bounded Spring test assembly. | Fixture wiring and changed scope-aware repository assertions. | Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `docs/egon/plan/2026-12-02-01-52-tenant-ingress-phase3-scope.md` | This Plan records the bounded implementation and check sequence. | Append RED/GREEN results, path audit and independent Manual Check and literal-rule evidence. | Record observed checks, boundaries and delivery commit evidence for the protected scope Step. | Step 1 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004 | Tianshu Admin scope |
| CREATE | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressScopeExceptionAdvice.java` | DdcGlobalExceptionHandler catches generic exceptions. | Specific forbidden handler with strict audit/no-store | Keep stable 403 or audit-unavailable 503 for scope denials. | Step 1 | PLAN-REQ-001, PLAN-REQ-004 | Tianshu Admin scope |
| CREATE | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeTestFixture.java` | Existing tests instantiate the services without a Spring context. | Real policy construction for focused tests | Share the existing default identity tenant and explicit test registries. | Step 1 | PLAN-REQ-001, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcConfigControllerTest.java` | The existing controller test mocks config-get scope hydration. | Verify the publish-by-ID controller entry. | Keep HTTP payload and response regression coverage and assert the service receives the path ID. | Step 1 | PLAN-REQ-001, PLAN-REQ-004 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/permission/PermissionProducerCoverageTest.java` | The existing producer test enumerates Spring mappings and raw transport resource metadata. | Catalog output must contain the three dedicated codes and the exact two Phase 2 HTTP scopes. | Enable the conditional ingress controllers in the test scan, skip server-bound RequestAttribute inputs and inspect emitted permission identities and access for both endpoints. | Step 1 | PLAN-REQ-001 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressConfigController.java` | Independent baseline producer compilation at 7c970dd4 rejects the existing config mapping as missing PermissionResource. | PUBLIC resource declaration and label for the fixed GET and HEAD config script. | Add only compiler-visible metadata describing the existing verified connector and anonymous config behavior. | Step 1 | PLAN-REQ-001 | Tianshu Admin scope |
| MODIFY | `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressLeaseController.java` | Independent baseline producer compilation at 7c970dd4 rejects the existing feed mapping as missing PermissionResource. | INTERNAL SERVICE resource declaration with the existing snapshot OAuth scope and label. | Add only compiler-visible metadata describing the already authenticated SERVICE-only feed. | Step 1 | PLAN-REQ-001 | Tianshu Admin scope |

## 6. Prerequisites, Constraints, and Plan Clarifications

### 6.1 Repository and worktree baseline

Baseline dev 7c970dd4. Apply the supplied workspace AGENTS.md and installed execute-plan resources. The untracked dependency review and parent paths are excluded.

### 6.2 Build, test, and environment prerequisites

| Concern | Exact command/source | Required state | Validation boundary |
| --- | --- | --- | --- |
| Toolchain | mvn -v | Java 25 and Maven 3.9.14 currently available | Local build |
| Dependencies | mvn -o | Reuse the Phase 2 offline repository tracking mode and disable stale incremental compilation | No downloads |
| Runtime | No shared environment commands | Use test-local mocks and MyBatis mapping execution | Admin module only |

### 6.3 Immutable constraints and approved decisions

Preserve DTOs, existing migrations, frontend, deployment overlays, old authority and parent-owned workflow code. No dependency or environment changes.

### 6.4 Plan Clarifications

| ID | Small implementation inference | Repository evidence | Why semantics are unchanged | Impact if wrong |
| --- | --- | --- | --- | --- |
| PLAN-CLAR-001 | Use stable config scope independent of visibility metadata | Config lookup uses physical business/app/env and resource key | Removes binding removal as an authorization bypass | Test with no visibility binding |
| PLAN-CLAR-002 | Use verified existing registry for data tenant | DdcTenantRegistry resolves a unique enabled mapping | No fallback or caller-provided tenant | Test wrong MDC and identity independently |
| PLAN-CLAR-003 | Use PUBLISH by ID without READ command dependency | Current publish controller reads config solely to hydrate scope | Preserves distinct capability and hides YAML during hydration | Verify PUBLISH-only user path and replay |
| PLAN-CLAR-004 | Exclude the platform-owned document from machine delivery | Cache and native snapshot share normal runtime configuration | Control document stays in the management/desired workflow | Test denied response before I/O |

## 7. Ordered File-by-file Implementation Steps

### Step 1 — Isolate the tenant-ingress control scope

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Dependencies: None
- Baseline state: dev 7c970dd4 with Phase 2 feed and generic config services
- Observable outcome: Only the verified control-owner user with requested capability can access the document through the owning operation
- End state: All listed Admin entry points are guarded and parent workflow hooks can be added in a later Step
- Test-first gate: Required — ordinary authorization currently reaches the reserved config and task paths and produces non-empty reads or runtime calls
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeIsolationTest.java`

- Purpose: Start with existing entry points and an authenticated ordinary principal. Add owner and wrong-tenant cases with real RBAC principals and MyBatis bound SQL for page and count.
- Symbols: Reserved-policy authorization, scope immutability, replay denial, machine exclusions and pre-pagination SQL regression tests
- Repository evidence: Existing config command, task and metadata service fixtures use tenant MDC and Mockito. Rbac3UserDetails accepts an identity bound to its permission snapshot.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Before production implementation for the RED test.
- Contract/signature changes: Reserved-policy authorization, scope immutability, replay denial, machine exclusions and pre-pagination SQL regression tests
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Start with existing entry points and an authenticated ordinary principal. Add owner and wrong-tenant cases with real RBAC principals and MyBatis bound SQL for page and count.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: Baseline RED reproduces missing enforcement.

#### File 2 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/vo/DdcTenantIngressScopeVO.java`

- Purpose: Bind one exact application configuration and metadata tuple to the existing MyBatis queries.
- Symbols: Immutable canonical tuple for SQL query filters
- Repository evidence: Config rows have biz/env/app/config_key and task rows have the same scope. Binding metadata is separate.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Immutable canonical tuple for SQL query filters
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Bind one exact application configuration and metadata tuple to the existing MyBatis queries.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 3 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressControlProperties.java`

- Purpose: Parameterize the approved control owner uniformly in every profile and resolve the data tenant through the registry.
- Symbols: Validated control-owner identity property with the contract default
- Repository evidence: DdcTenantRegistry already resolves identity tenants to enabled unique data-tenant bindings.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001.
- Contract/signature changes: Validated control-owner identity property with the contract default
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Parameterize the approved control owner uniformly in every profile and resolve the data tenant through the registry.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 4 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/permission/DdcPermissionCodes.java`

- Purpose: Register the three dedicated codes through the existing producer without assigning roles.
- Symbols: TENANT_INGRESS_READ, TENANT_INGRESS_WRITE and TENANT_INGRESS_PUBLISH definitions and localized labels
- Repository evidence: PermissionDefinition and PermissionMessage annotate the existing Java permission code producer.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001.
- Contract/signature changes: TENANT_INGRESS_READ, TENANT_INGRESS_WRITE and TENANT_INGRESS_PUBLISH definitions and localized labels
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Register the three dedicated codes through the existing producer without assigning roles.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 5 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressAccessPolicy.java`

- Purpose: Verify an authenticated RBAC principal, the configured identity tenant, its registry-resolved data tenant, the matching MDC tenant and actor, and the requested dedicated permission. Identify persisted rows without the visibility binding.
- Symbols: Named always-on policy with canonical scope predicates, capability checks and metadata/machine denial
- Repository evidence: DdcTenantContextFilter resolves trusted user actor and tenant into MDC. DdcI18nScopeValidator checks actual Rbac3UserDetails snapshot permissions.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002.
- Contract/signature changes: Named always-on policy with canonical scope predicates, capability checks and metadata/machine denial
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Verify an authenticated RBAC principal, the configured identity tenant, its registry-resolved data tenant, the matching MDC tenant and actor, and the requested dedicated permission. Identify persisted rows without the visibility binding.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 6 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressScopeExceptionAdvice.java`

- Purpose: Translate the new scope denial marker at the existing HTTP boundary.
- Symbols: Named advice and scoped forbidden handler.
- Repository evidence: DdcGlobalExceptionHandler converts generic exceptions to an internal failure. DdcAdminAuthenticationEntryPoint performs audited denials.
- Dependencies and consumers: IdpSecurityObservationFilter, MVC and scope policy marker.
- Why now: Preserve strict denied-response semantics before connecting new guards.
- Contract/signature changes: Scope-specific 403 and no-store on confirmed audit, 503 with existing audit-unavailable code when audit fails.
- Input/output and state mapping: Scope denial marker to stable ResultRecord with audited HTTP status.
- Error and edge behavior: No YAML, principal data or internal exception message leaves the handler.
- Standards impact: MC-ARCH-001, MC-LOG-001, MC-BEAN-001, MC-TEST-001. Keep the explicit controller advice and safe response.
- Literal rule enforcement: Rule 4 and Rule 11 preserve the stable Bean name and current security-to-MVC boundary.
- Required change: Handle only the new scope rejection marker and invoke the existing strict authorization denial audit before writing output.
- Verification contribution: A focused MVC denial assertion and static confirmation of the existing audit bridge.
- After this file: A denied scope operation has a stable transport error.

#### File 7 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcConfigItemMapper.java`

- Purpose: Match the reserved config key plus exact business, environment and application. Pass the same scope to all matching read statements.
- Symbols: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Repository evidence: The Mapper already has scoped named page and count statements.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved config key plus exact business, environment and application. Pass the same scope to all matching read statements.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 8 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcConfigItemMapper.xml`

- Purpose: Match the reserved config key plus exact business, environment and application. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Symbols: Protected row predicate before the order/limit/offset, with identical count semantics.
- Repository evidence: Existing WHERE fragments feed page and count, and list where applicable.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Protected row predicate before the order/limit/offset, with identical count semantics.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved config key plus exact business, environment and application. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 9 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcConfigItemRepository.java`

- Purpose: Match the reserved config key plus exact business, environment and application. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Symbols: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Repository evidence: The internal repository contract already exposes list/page queries.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved config key plus exact business, environment and application. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 10 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcConfigItemRepositoryImpl.java`

- Purpose: Match the reserved config key plus exact business, environment and application. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Symbols: Identical scope exclusion in row and count calls.
- Repository evidence: The Egon repository resolves the current data tenant and binds PageQuery offset and size.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Identical scope exclusion in row and count calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved config key plus exact business, environment and application. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 11 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcPublishTaskMapper.java`

- Purpose: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Pass the same scope to all matching read statements.
- Symbols: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Repository evidence: The Mapper already has scoped named page and count statements.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Pass the same scope to all matching read statements.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 12 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcPublishTaskMapper.xml`

- Purpose: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Symbols: Protected row predicate before the order/limit/offset, with identical count semantics.
- Repository evidence: Existing WHERE fragments feed page and count, and list where applicable.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Protected row predicate before the order/limit/offset, with identical count semantics.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 13 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcPublishTaskRepository.java`

- Purpose: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Symbols: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Repository evidence: The internal repository contract already exposes list/page queries.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 14 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcPublishTaskRepositoryImpl.java`

- Purpose: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Symbols: Identical scope exclusion in row and count calls.
- Repository evidence: The Egon repository resolves the current data tenant and binds PageQuery offset and size.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Identical scope exclusion in row and count calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the exact task business, environment, application and config key. Preserve ordinary history rows with nullable scope fields. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 15 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcAppMapper.java`

- Purpose: Match the reserved business application in metadata pages. Pass the same scope to all matching read statements.
- Symbols: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Repository evidence: The Mapper already has scoped named page and count statements.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business application in metadata pages. Pass the same scope to all matching read statements.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 16 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcAppMapper.xml`

- Purpose: Match the reserved business application in metadata pages. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Symbols: Protected row predicate before the order/limit/offset, with identical count semantics.
- Repository evidence: Existing WHERE fragments feed page and count, and list where applicable.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Protected row predicate before the order/limit/offset, with identical count semantics.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business application in metadata pages. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 17 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcAppRepository.java`

- Purpose: Match the reserved business application in metadata pages. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Symbols: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Repository evidence: The internal repository contract already exposes list/page queries.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business application in metadata pages. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 18 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcAppRepositoryImpl.java`

- Purpose: Match the reserved business application in metadata pages. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Symbols: Identical scope exclusion in row and count calls.
- Repository evidence: The Egon repository resolves the current data tenant and binds PageQuery offset and size.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Identical scope exclusion in row and count calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business application in metadata pages. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 19 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceMapper.java`

- Purpose: Match the reserved business namespace in metadata pages. Pass the same scope to all matching read statements.
- Symbols: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Repository evidence: The Mapper already has scoped named page and count statements.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business namespace in metadata pages. Pass the same scope to all matching read statements.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 20 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceMapper.xml`

- Purpose: Match the reserved business namespace in metadata pages. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Symbols: Protected row predicate before the order/limit/offset, with identical count semantics.
- Repository evidence: Existing WHERE fragments feed page and count, and list where applicable.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Protected row predicate before the order/limit/offset, with identical count semantics.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business namespace in metadata pages. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 21 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceRepository.java`

- Purpose: Match the reserved business namespace in metadata pages. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Symbols: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Repository evidence: The internal repository contract already exposes list/page queries.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business namespace in metadata pages. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 22 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceRepositoryImpl.java`

- Purpose: Match the reserved business namespace in metadata pages. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Symbols: Identical scope exclusion in row and count calls.
- Repository evidence: The Egon repository resolves the current data tenant and binds PageQuery offset and size.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Identical scope exclusion in row and count calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match the reserved business namespace in metadata pages. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 23 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceEnvAppBindingMapper.java`

- Purpose: Match either reserved endpoint in joined binding pages and counts. Pass the same scope to all matching read statements.
- Symbols: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Repository evidence: The Mapper already has scoped named page and count statements.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Existing statements accept the optional reserved-scope VO as a bind parameter.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match either reserved endpoint in joined binding pages and counts. Pass the same scope to all matching read statements.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 24 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceEnvAppBindingMapper.xml`

- Purpose: Match either reserved endpoint in joined binding pages and counts. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Symbols: Protected row predicate before the order/limit/offset, with identical count semantics.
- Repository evidence: Existing WHERE fragments feed page and count, and list where applicable.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Protected row predicate before the order/limit/offset, with identical count semantics.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match either reserved endpoint in joined binding pages and counts. Apply the predicate before pagination without changing tenant, active-row or ordering semantics.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 25 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceEnvAppBindingRepository.java`

- Purpose: Match either reserved endpoint in joined binding pages and counts. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Symbols: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Repository evidence: The internal repository contract already exposes list/page queries.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Explicit searchVisible or findAllVisible methods alongside existing internal calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match either reserved endpoint in joined binding pages and counts. Allow the owning service to supply reserved-scope exclusion through the existing repository layer.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 26 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceEnvAppBindingRepositoryImpl.java`

- Purpose: Match either reserved endpoint in joined binding pages and counts. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Symbols: Identical scope exclusion in row and count calls.
- Repository evidence: The Egon repository resolves the current data tenant and binds PageQuery offset and size.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Identical scope exclusion in row and count calls.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Match either reserved endpoint in joined binding pages and counts. Keep current permission-independent internal callers available and use the scoped overload on protected service paths.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 27 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigService.java`

- Purpose: Use request scope before lookups where it is authoritative and use persisted scope on ID-based actions. Forbid reserved deletion outright. Keep regular CQE writes and version transaction behavior.
- Symbols: Guard preview, create, upsert, update, rollback, get, find, versions, pageVersions, list/page and both deletes. Deny generic runtime pull.
- Repository evidence: Config get/find/history and writes share repository methods. Namespace membership is only projected for visibility.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Guard preview, create, upsert, update, rollback, get, find, versions, pageVersions, list/page and both deletes. Deny generic runtime pull.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use request scope before lookups where it is authoritative and use persisted scope on ID-based actions. Forbid reserved deletion outright. Keep regular CQE writes and version transaction behavior.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 28 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishService.java`

- Purpose: Require the PUBLISH capability before entering uncertain-outcome recovery and before committed replay response. Guard the actual locked config or task. Leave acceptance and dispatcher algorithms for the integration Step.
- Symbols: Guard publish by persisted ID, direct publish, committed replay and retry.
- Repository evidence: Native publish validates and can recover a committed task after RuntimeException. Retry locks the task after a scoped config lock.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-004.
- Contract/signature changes: Guard publish by persisted ID, direct publish, committed replay and retry.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Require the PUBLISH capability before entering uncertain-outcome recovery and before committed replay response. Guard the actual locked config or task. Leave acceptance and dispatcher algorithms for the integration Step.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 29 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcConfigController.java`

- Purpose: Keep the same annotated API and path ID. Delegate scope hydration to the publication entry service.
- Symbols: Use publishById to enforce PUBLISH without requiring separate READ or exposing stored plaintext.
- Repository evidence: Publish reads the draft via configService.get only to hydrate scope from the path ID.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-004.
- Contract/signature changes: Use publishById to enforce PUBLISH without requiring separate READ or exposing stored plaintext.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Keep the same annotated API and path ID. Delegate scope hydration to the publication entry service.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 30 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryService.java`

- Purpose: Pass the same optional exclusion to page/count and list. Verify dedicated READ before projecting a reserved task or performing historical/native evidence lookup.
- Symbols: Apply scope exclusion in page and list; guard detail before projection.
- Repository evidence: Raw page and projected queries currently trust the repository tenant filter.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Apply scope exclusion in page and list; guard detail before projection.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Pass the same optional exclusion to page/count and list. Verify dedicated READ before projecting a reserved task or performing historical/native evidence lookup.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 31 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/cache/DdcCacheService.java`

- Purpose: Restrict plaintext cache APIs to regular runtime configuration and leave other cache calls unchanged.
- Symbols: Reject canonical reserved runtime cache scope before I/O.
- Repository evidence: Rebuild writes current content to Redis and check/page return both Redis and database plaintext.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-004.
- Contract/signature changes: Reject canonical reserved runtime cache scope before I/O.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Restrict plaintext cache APIs to regular runtime configuration and leave other cache calls unchanged.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 32 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigSnapshotService.java`

- Purpose: Keep the native not-published response and prevent the control document from entering runtime snapshots or receipt reads.
- Symbols: Reject canonical reserved workload scope before binding, repository read or snapshot generation.
- Repository evidence: Native workload chooses scope before reading the published item and version.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-004.
- Contract/signature changes: Reject canonical reserved workload scope before binding, repository read or snapshot generation.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Keep the native not-published response and prevent the control document from entering runtime snapshots or receipt reads.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 33 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcAppService.java`

- Purpose: Check stable app identity before all mutations and filter direct reads/list/page. Reserve app-code creation to prevent a same-tenant metadata collision.
- Symbols: Protect reserved app creation, update, enable/disable and deletion. Filter reads and SQL pages.
- Repository evidence: App code is unique within data tenant and updates target a persisted public ID.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-002, PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-002, PLAN-REQ-003.
- Contract/signature changes: Protect reserved app creation, update, enable/disable and deletion. Filter reads and SQL pages.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Check stable app identity before all mutations and filter direct reads/list/page. Reserve app-code creation to prevent a same-tenant metadata collision.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-002, PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 34 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceService.java`

- Purpose: Prevent ordinary mutations and apply exclusion to list, detail and page paths including the export caller.
- Symbols: Protect and filter reserved namespace metadata and export.
- Repository evidence: Namespace metadata has a persisted business and namespace code and the namespace export uses this page.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-002, PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-002, PLAN-REQ-003.
- Contract/signature changes: Protect and filter reserved namespace metadata and export.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Prevent ordinary mutations and apply exclusion to list, detail and page paths including the export caller.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-002, PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 35 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingService.java`

- Purpose: Check both endpoints on every binding mutation, including retargeting, and filter eligible reads before projection.
- Symbols: Protect existing and requested reserved binding endpoints and hide them from unprivileged list/page/visibility.
- Repository evidence: Joined binding reads provide current app and namespace identities; updates can point at new endpoints.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-002, PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-002, PLAN-REQ-003.
- Contract/signature changes: Protect existing and requested reserved binding endpoints and hide them from unprivileged list/page/visibility.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Check both endpoints on every binding mutation, including retargeting, and filter eligible reads before projection.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-002, PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 36 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcEnvService.java`

- Purpose: Protect the scoped metadata selector while keeping shared environment metadata and unscoped queries available.
- Symbols: Skip the exact reserved namespace environment page for readers without dedicated permission.
- Repository evidence: Scoped environment page queries bindings directly; scoped list delegates to binding visibility.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Skip the exact reserved namespace environment page for readers without dedicated permission.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Protect the scoped metadata selector while keeping shared environment metadata and unscoped queries available.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 37 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryService.java`

- Purpose: Apply the same reserved application visibility boundary before conversion and parent lookup.
- Symbols: Hide the reserved metadata application without matching owner READ.
- Repository evidence: Read-only logical catalog uses the repository directly for by-ID and list application reads.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-003
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-003.
- Contract/signature changes: Hide the reserved metadata application without matching owner READ.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Apply the same reserved application visibility boundary before conversion and parent lookup.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-003.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 38 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacade.java`

- Purpose: Require owner READ before direct task/ack reads and retain authorized PUBLISH command response projection.
- Symbols: Guard direct Java task details and distinguish read and command results.
- Repository evidence: Config delegates to guarded services, but task detail reads repository tasks and acknowledgements directly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-004.
- Contract/signature changes: Guard direct Java task details and distinguish read and command results.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Require owner READ before direct task/ack reads and retain authorized PUBLISH command response projection.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 39 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/bootstrap/TianshuInitialConfigOperator.java`

- Purpose: Preserve regular operator behavior while making it subject to the same reserved document gate.
- Symbols: Import the always-on policy with explicit assembly support.
- Repository evidence: Explicit OperatorApplication imports config/publish services for regular initial YAML and binds a SYSTEM actor.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-004.
- Contract/signature changes: Import the always-on policy with explicit assembly support.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Preserve regular operator behavior while making it subject to the same reserved document gate.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 40 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeTestFixture.java`

- Purpose: Share real control-scope construction across focused tests.
- Symbols: Test policy factory with an empty or supplied tenant registry.
- Repository evidence: Baseline tests use explicit construction for existing services.
- Dependencies and consumers: DdcTenantIngressAccessPolicy and existing unit/integration fixtures.
- Why now: Existing regression tests need the same policy without duplicating property and registry setup.
- Contract/signature changes: Test-only factory for real policy assembly.
- Input/output and state mapping: Existing default control identity and each fixture's data tenant registry.
- Error and edge behavior: Empty registry fails closed for protected scope.
- Standards impact: MC-REUSE-001, MC-SCOPE-001, MC-TEST-001.
- Literal rule enforcement: Rule 11 preserves test-only code under the original module.
- Required change: Support existing regular-scoped regression fixtures without exposing unsupported production constructors.
- Verification contribution: Existing tests use real production authorization with no mock bypass.
- After this file: The production dependency can be assembled by both plain and Spring-bound test fixtures.

#### File 41 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcConfigControllerTest.java`

- Purpose: Retain the existing HTTP publication contract test.
- Symbols: Publish HTTP regression delegates to the guarded service by path ID.
- Repository evidence: The existing test mocks config lookup used solely for publish scope hydration.
- Dependencies and consumers: DdcConfigController and DdcPublishService.publishById.
- Why now: The controller wiring is implemented and needs its original regression around the new owning service.
- Contract/signature changes: HTTP paths, request fields and response stay compatible.
- Input/output and state mapping: Path ID, submitted change ID, version and timeout pass through the guarded service entry.
- Error and edge behavior: Existing normal-scope caller response and scope-denial MVC assertions.
- Standards impact: MC-VALID-001, MC-SCOPE-001, MC-TEST-001.
- Literal rule enforcement: Rule 2 and Rule 11 preserve the owning HTTP boundary and layer direction.
- Required change: Replace the obsolete draft-get mock with the guarded publish-by-ID service expectation.
- Verification contribution: Existing HTTP regression runs alongside the focused scope-isolation assertions.
- After this file: Controller contract and service hydration are verified separately.

#### File 42 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcAppControllerTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 43 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingServiceTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 44 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigServiceTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 45 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishPreparationTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 46 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryServiceTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 47 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacadeTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 48 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryServiceTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 49 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcServiceObservationRepositoryTest.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 50 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcConfigDeliveryPersistenceIT.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 51 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcOperationLogCutoverIT.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 52 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/IsolatedTianshuCatalogProvisioningIT.java`

- Purpose: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Symbols: Fixture wiring and changed scope-aware repository assertions.
- Repository evidence: Existing test constructs a touched service or imports it directly in a bounded Spring test assembly.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Fixture wiring and changed scope-aware repository assertions.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Use the real policy with a fixture registry whenever the constructor is used. Retain baseline tests and adjust assertions for the explicit query exclusion parameter.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

#### File 53 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/permission/PermissionProducerCoverageTest.java`

- Purpose: Restore the approved permission publication path for the three new controlled-scope permission codes.
- Symbols: Catalog output must contain the three dedicated codes and the exact two Phase 2 HTTP scopes.
- Repository evidence: The existing producer test enumerates Spring mappings and raw transport resource metadata.
- Dependencies and consumers: Existing permission producer annotations and local fragment coverage.
- Why now: The producer cannot export dedicated permissions while the baseline Phase 2 mappings lack metadata.
- Contract/signature changes: Metadata mirrors the verified existing transport; application mappings and authentication stay the same.
- Input/output and state mapping: Public GET and HEAD script metadata and INTERNAL SERVICE POST metadata enter the existing permission fragment.
- Error and edge behavior: The isolated RED command fails on both missing resource declarations. GREEN proves distinct public and internal access.
- Standards impact: MC-ARCH-001, MC-REUSE-001, MC-SCOPE-001, MC-TEST-001.
- Literal rule enforcement: Rule 11 retains the existing controller roles and catalog producer.
- Required change: Enable the conditional ingress controllers in the test scan, skip server-bound RequestAttribute inputs and inspect emitted permission identities and access for both endpoints.
- Verification contribution: The permission-producer profile must emit and validate the actual protected metadata.
- After this file: Scope permission output and the relevant existing HTTP boundary are auditable.

#### File 54 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressConfigController.java`

- Purpose: Restore the approved permission publication path for the three new controlled-scope permission codes.
- Symbols: PUBLIC resource declaration and label for the fixed GET and HEAD config script.
- Repository evidence: Independent baseline producer compilation at 7c970dd4 rejects the existing config mapping as missing PermissionResource.
- Dependencies and consumers: Existing permission producer annotations and local fragment coverage.
- Why now: The producer cannot export dedicated permissions while the baseline Phase 2 mappings lack metadata.
- Contract/signature changes: Metadata mirrors the verified existing transport; application mappings and authentication stay the same.
- Input/output and state mapping: Public GET and HEAD script metadata and INTERNAL SERVICE POST metadata enter the existing permission fragment.
- Error and edge behavior: The isolated RED command fails on both missing resource declarations. GREEN proves distinct public and internal access.
- Standards impact: MC-ARCH-001, MC-REUSE-001, MC-SCOPE-001, MC-TEST-001.
- Literal rule enforcement: Rule 11 retains the existing controller roles and catalog producer.
- Required change: Add only compiler-visible metadata describing the existing verified connector and anonymous config behavior.
- Verification contribution: The permission-producer profile must emit and validate the actual protected metadata.
- After this file: Scope permission output and the relevant existing HTTP boundary are auditable.

#### File 55 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressLeaseController.java`

- Purpose: Restore the approved permission publication path for the three new controlled-scope permission codes.
- Symbols: INTERNAL SERVICE resource declaration with the existing snapshot OAuth scope and label.
- Repository evidence: Independent baseline producer compilation at 7c970dd4 rejects the existing feed mapping as missing PermissionResource.
- Dependencies and consumers: Existing permission producer annotations and local fragment coverage.
- Why now: The producer cannot export dedicated permissions while the baseline Phase 2 mappings lack metadata.
- Contract/signature changes: Metadata mirrors the verified existing transport; application mappings and authentication stay the same.
- Input/output and state mapping: Public GET and HEAD script metadata and INTERNAL SERVICE POST metadata enter the existing permission fragment.
- Error and edge behavior: The isolated RED command fails on both missing resource declarations. GREEN proves distinct public and internal access.
- Standards impact: MC-ARCH-001, MC-REUSE-001, MC-SCOPE-001, MC-TEST-001.
- Literal rule enforcement: Rule 11 retains the existing controller roles and catalog producer.
- Required change: Add only compiler-visible metadata describing the already authenticated SERVICE-only feed.
- Verification contribution: The permission-producer profile must emit and validate the actual protected metadata.
- After this file: Scope permission output and the relevant existing HTTP boundary are auditable.

#### File 56 — `MODIFY docs/egon/plan/2026-12-02-01-52-tenant-ingress-phase3-scope.md`

- Purpose: Record observed checks, boundaries and delivery commit evidence for the protected scope Step.
- Symbols: Append RED/GREEN results, path audit and independent Manual Check and literal-rule evidence.
- Repository evidence: This Plan records the bounded implementation and check sequence.
- Dependencies and consumers: Tianshu Admin existing controller, service or Egon repository path for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004
- Why now: Maintain the prerequisite ordering and owning boundary for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- Contract/signature changes: Append RED/GREEN results, path audit and independent Manual Check and literal-rule evidence.
- Input/output and state mapping: Canonical policy tuple or existing caller inputs through the named scope-aware boundary. Ordinary inputs retain the prior query or write behavior.
- Error and edge behavior: Deny missing or mismatched authority before projection, persistence or downstream effects where applicable. Preserve regular error semantics.
- Standards impact: MC-ARCH-001, MC-SCOPE-001, MC-TEST-001. Keep current service/repository architecture and focused checks.
- Literal rule enforcement: Rule 11 preserves the traditional layer and existing Egon MyBatis persistence path.
- Required change: Record observed checks, boundaries and delivery commit evidence for the protected scope Step.
- Verification contribution: Named focused test, service regression or static scope inspection for PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004.
- After this file: The named boundary is present and included in the final candidate verification.

- Validation working directory: /Users/mario/SelfProject/Stellar-Enclosure/tianshu-service
- Verification command: `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressScopeIsolationTest,DdcConfigServiceTest,DdcPublishPreparationTest,DdcPublishTaskQueryServiceTest,DdcManagementFacadeTest,DdcConfigControllerTest,DdcAppControllerTest,DdcNamespaceEnvAppBindingServiceTest,DdcLogicalCatalogQueryServiceTest,DdcCacheServiceTest,DdcConfigSnapshotServiceTest,DdcConfigPagingRepositoryTest,DdcOperationalPagingRepositoryTest,DdcMetadataPagingRepositoryTest,DdcAdminContextSmokeTest,DdcManagedUserRuntimeTest,DdcAdminSecurityIntegrationTest,DdcTenantIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- Expected result: Focused assertions and Admin test compilation pass. Mapped list, page and count predicates exclude reserved scope when provided.
- Failure returns to: Owning ordered file and focused test
- Completion criteria: Passing focused tests and independent gates with an exact local commit
- Rollback: Path-limited commit revert before any dependent integration change
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/permission/PermissionProducerCoverageTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressConfigController.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressLeaseController.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcConfigControllerTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeTestFixture.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressScopeExceptionAdvice.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressScopeIsolationTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/vo/DdcTenantIngressScopeVO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressControlProperties.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/permission/DdcPermissionCodes.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/ingress/DdcTenantIngressAccessPolicy.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcConfigItemMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcConfigItemMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcConfigItemRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcConfigItemRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcPublishTaskMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcPublishTaskMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcPublishTaskRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcPublishTaskRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcAppMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcAppMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcAppRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcAppRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcNamespaceEnvAppBindingMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcNamespaceEnvAppBindingMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcNamespaceEnvAppBindingRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcNamespaceEnvAppBindingRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcConfigController.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/cache/DdcCacheService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigSnapshotService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcAppService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcEnvService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacade.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/bootstrap/TianshuInitialConfigOperator.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/controller/DdcAppControllerTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcNamespaceEnvAppBindingServiceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcConfigServiceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishPreparationTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/publish/DdcPublishTaskQueryServiceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/management/DdcManagementFacadeTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/metadata/DdcLogicalCatalogQueryServiceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcServiceObservationRepositoryTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcConfigDeliveryPersistenceIT.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/DdcOperationLogCutoverIT.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/integration/IsolatedTianshuCatalogProvisioningIT.java`, `docs/egon/plan/2026-12-02-01-52-tenant-ingress-phase3-scope.md`
- Commit: feat(tianshu): isolate tenant ingress control scope

## 8. Test, Validation, and Quality Gates

| Gate/order | Working directory | Command or method | Scope | Expected result | Failure returns to | Requirements/runtime boundary |
| --- | --- | --- | --- | --- | --- | --- |
| RED | tianshu-service | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressScopeIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` | Existing service entry contract | Fail due to missing reserved-scope authorization | File 1 | All; local module |
| GREEN | tianshu-service | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Dmaven.compiler.useIncrementalCompilation=false -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressScopeIsolationTest,DdcConfigServiceTest,DdcPublishPreparationTest,DdcPublishTaskQueryServiceTest,DdcManagementFacadeTest,DdcConfigControllerTest,DdcAppControllerTest,DdcNamespaceEnvAppBindingServiceTest,DdcLogicalCatalogQueryServiceTest,DdcCacheServiceTest,DdcConfigSnapshotServiceTest,DdcConfigPagingRepositoryTest,DdcOperationalPagingRepositoryTest,DdcMetadataPagingRepositoryTest,DdcAdminContextSmokeTest,DdcManagedUserRuntimeTest,DdcAdminSecurityIntegrationTest,DdcTenantIsolationTest -Dsurefire.failIfNoSpecifiedTests=false test` | Focused permissions and regular regressions | Exit 0 | Owning file | All; local module |
| Mapped SQL | tianshu-service | DdcTenantIngressScopeIsolationTest built-in MyBatis bound SQL assertions | List/page/count and tenant predicates | Identical exclusion branch before LIMIT and count | DAO/mapper paths | PLAN-REQ-003; mapper integration |
| Permission producer | Isolated Tianshu source checkout | `mvn -o -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -Ppermission-producer -Dpermission.commit=7c970dd4aee4ad3ff86894c2a895536b72729b7f -Dpermission.buildId=phase3-scope-verified -pl stellar-enclosure-tianshu-admin -am -Dtest=PermissionProducerCoverageTest#tenantIngressExportContainsTheDedicatedCodesAndSeparateConnectorBoundaries,DdcManagedUserRuntimeTest,DdcTenantIngressHttpTest,DdcTenantIngressScopeIsolationTest,DdcConfigControllerTest,DdcConfigServiceTest,DdcPublishPreparationTest,DdcPublishTaskQueryServiceTest,DdcMetadataPagingRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false clean verify` | Emitted scope permissions, unchanged PUBLIC and INTERNAL SERVICE behavior, focused test selection and aggregate artifact | Exit 0 and verified permission artifact | Producer coverage and owned metadata declarations | PLAN-REQ-001 and PLAN-REQ-004; module and artifact |
| Static scope | tianshu-service | `git diff --check` and path-limited staged diff | Exact Step paths | Exit 0 and only authorized paths | Owning path | All; static |

## 9. Migration, Compatibility, Rollout, and Rollback

N/A for migration and rollout under §5. This commit changes access enforcement only. The default owner maps through verified control tenancy. Dedicated permission definitions are registered by the existing Java producer, with role grants supplied separately by the authorized permission workflow. Revert the Step before dependent workflow integrations if necessary.

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Effective Spec section | Steps | Files | Tests/gates | Completion evidence |
| --- | --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §5, §5.1 and §7 T08 | Step 1 | §5 scoped file inventory | Focused authority and mapper tests | Real owner succeeds, ordinary identity or missing/mismatched context fails |
| PLAN-REQ-002 | §5, §5.1 and §7 T08 | Step 1 | §5 scoped file inventory | Focused authority and mapper tests | Delete by either selector and app/namespace/binding changes are denied |
| PLAN-REQ-003 | §5, §5.1 and §7 T08 | Step 1 | §5 scoped file inventory | Focused authority and mapper tests | Equivalent mapped WHERE predicates for page and count plus list and ID non-disclosure |
| PLAN-REQ-004 | §5, §5.1 and §7 T08 | Step 1 | §5 scoped file inventory | Focused authority and mapper tests | No reserved data or write reaches the alternate path without the intended authority |

## 11. Risks, Blockers, and User Decisions

| ID | Risk or decision | Impacted Steps/files | Evidence | Owner | Status/action |
| --- | --- | --- | --- | --- | --- |
| RISK-001 | Permission producer registration must be activated by normal release workflow | DdcPermissionCodes | Existing permission-as-code producer has no role grant side effect | Release owner | Runtime follow-up |
| RISK-002 | Other Phase 3 work and full runtime checks belong to parent | Config and publish services | Explicit overlap restriction and existing local target directories | Parent | Sequence after scope commit |

## 12. Review and Acceptance

### 12.1 Original requirement fidelity

The source contract and bounded scope assignment are covered by the Step aliases.

### 12.2 Spec consistency

The single policy consumes existing authority and preserves the public API and persistence model.

### 12.3 Repository executability

The plan maps observed symbols to exact paths and separates destructive/live actions from local test execution.

### 12.4 Test and release completeness

Focused RED/GREEN and statement binding are the Step evidence. Host, deployment and permission activation acceptance remain outside this local change.

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | Traditional Controller → Service → Repository → Egon Mapper layout remains the owning path. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-REUSE-001 | Applicable | PASS | Reuse Rbac3UserDetails, DdcTenantRegistry, Egon current-tenant routing and existing query DTOs. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-DEP-001 | Applicable | PASS | No dependency, plugin, code generation, BOM or migration is needed. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-NAME-001 | Applicable | PASS | New policy, immutable scope VO and control properties have exact roles and match the source tree. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-VALID-001 | Applicable | PASS | Existing validators own payload shape. RBAC and metadata identity are stateful policy checks. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-MODEL-001 | Applicable | PASS | The query scope and configuration properties are immutable values, consistent with the effective record rule. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-CONVERT-001 | Not applicable | N/A | No representation conversion changes. Existing MapStruct converters remain the projection boundary. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-LOG-001 | Applicable | PASS | Use named Lombok service stereotypes and fixed public rejection codes without sensitive YAML/principal fields. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-BEAN-001 | Applicable | PASS | Use final constructor dependencies, explicit Autowired and stable names; see Admin scan and operator imports. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-UTIL-001 | Applicable | PASS | Use existing Spring Security and JDK only for authorization helpers. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-JSON-001 | Not applicable | N/A | No API JSON model, manifest schema or Jackson mapping changes. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-TIME-001 | Not applicable | N/A | Existing publish clocks and metadata timestamps remain unchanged. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-CONFIG-001 | Applicable | PASS | The single defaulted property is available at the binding boundary in every Spring profile. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-PATTERN-001 | Applicable | PASS | One policy for capability and stable scope, with direct use-case integration and no extra dispatch layer. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-SCOPE-001 | Applicable | PASS | One exact path-limited commit; preserve Phase 2, other Phase 3 chains, integrations and candidate deployments. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-TEST-001 | Applicable | PASS | Focused RED/GREEN regression, MyBatis bound queries, Admin regression and git diff check. | Check final candidate against §7 | Record actual observed evidence during execution |
| MC-BLOCKER-001 | Applicable | PASS | Existing Maven modules and dependencies suffice. Review exact integration ownership before editing production. | Check final candidate against §7 | Record actual observed evidence during execution |

### 12.6 Final verdict

PASS — Ready for user review

## Java / CQE contract review

The immutable scope VO is a value. Input validation remains at existing owners. Scoped SQL uses existing Egon MyBatis contracts. No business uniqueness key or persistence model changes, no event introduced, and the three-layer Admin source structure stays in place.

## Backend generation and dependency evidence

This Step is in an existing traditional three-layer Admin module. Existing queries and permission components suffice. No generated CRUD, DDL, dependency or migration work is needed.

## Intent-preserving planning revisions

- The scope rejection maps to a specific audited advice. The generic Admin MVC catch-all maps AccessDeniedException to the internal-failure response, so the scope permission boundary requires a dedicated 403/no-store or existing audit-unavailable 503. The parent desired-workflow error handler remains separately owned.
- The validated offline reactor reuses the Phase 2 tracking mode. The permission-bypass test trace uses T08; T09 governs legacy SERVICE and routing acceptance.
- Existing direct-construction tests share a test-only policy factory. Production identity checks have no compatibility fallback or test bypass.
- The existing HTTP publish regression expected an internal plaintext config hydration call that the guarded publish-by-ID entry replaces. Its mock now uses the approved service entry and the same public request/response contract.

- A fresh, unchanged git archive of 7c970dd4 reproduced the permission producer failure on both Phase 2 controller mappings. The publisher compiles every mapping under its managed controller packages before exporting any new code. The parent approved the smallest correction of the missing PUBLIC and INTERNAL declarations as a prerequisite to publishing the three dedicated permissions. User/Service authentication, trusted transport, response, routes and the Phase 2 feed logic retain their baseline behavior. The independent compiler log is `/tmp/tianshu-phase3-scope-producer-baseline.log`.

## Scope execution evidence

The bounded candidate started at `7c970dd4aee4ad3ff86894c2a895536b72729b7f`. The parent approved the strict Plan and the focused Phase 2 metadata correction. The source diff uses the existing Admin Controller → Service → Repository → Egon Mapper call path. Event creation and desired-state publication belong to the parent integration Step.

| Requirement | Established behavior | Observed verification |
| --- | --- | --- |
| PLAN-REQ-001 | Each dedicated capability requires a verified RBAC user, configured control identity, mapped active data tenant and matching data-tenant and actor MDC. | Owner READ, independent PUBLISH, mismatched identity/data tenant/actor, authority-only principal and alternate bound owner fixtures. |
| PLAN-REQ-002 | The reserved key remains protected without a namespace binding. The draft tuple and metadata identity are frozen. Generic deletes and binding retargeting are denied. | Missing binding read regression, both config delete selectors, wrong namespace/environment/format, app claim or disable, namespace delete and binding create/update/delete assertions. |
| PLAN-REQ-003 | Config, publish-task and reserved metadata filtering uses the same bound predicate for list or page and count before pagination where applicable. | Actual MyBatis bound SQL parses through ShardingSphere PostgreSQL grammar. Disposable PostgreSQL 18.3 exact mapper predicate test returns correct first and second rows and total after filtering. Other tenants and soft-deleted rows are excluded. Nullable legacy task history remains visible. |
| PLAN-REQ-004 | Config and task queries, publish replay/retry, Java facade and generic machine delivery enforce the control scope. The dedicated failure maps to audited 403 or 503 without sending YAML. | Tests for direct and by-ID publish, persisted task replay before uncertainty recovery, task/Java facade detail, Redis and snapshot/retrieval blocking, MVC error transport and audit-unavailable response. |

### Observed validation runs

- RED at the unchanged production baseline executed five scope tests. All five failed at the intended assertions and had zero setup or compilation errors. See `/tmp/tianshu-phase3-scope-red.log`.
- The ordinary offline Admin reactor regression selected 160 tests. 148 passed with zero failures and errors. The 12 permission-producer-dependent managed-runtime cases were skipped by their profile condition in that run. See `/tmp/tianshu-phase3-scope-final.log`.
- The isolated PostgreSQL fixture used a fresh temporary data directory and a Unix-domain socket. The actual config and task exclusion predicates were taken from their Mapper XML and executed against ordinary, reserved, cross-tenant, soft-deleted and nullable archive rows. PostgreSQL 18.3 verified first page row, second page row and count. The instance stopped and its temporary directory was removed. See `/tmp/tianshu-phase3-scope-pg.log`.

### Manual checks against the candidate

| Check | Result | Evidence |
| --- | --- | --- |
| MC-ARCH-001 | PASS | The Admin package tree uses its existing three layers with the existing Egon persistence boundary. The configuration and task controller routes and DTOs are retained. |
| MC-REUSE-001 | PASS | Reuse Rbac3UserDetails, DdcTenantRegistry, DdcTenantContextExecutor, PermissionDefinition, PermissionMessage, IdpSecurityObservationFilter, existing MapStruct outputs and named MyBatis queries. |
| MC-DEP-001 | PASS | Scope commit contains no POM, BOM, dependency or tooling changes. PostgreSQL and the producer toolchain were available locally. |
| MC-NAME-001 | PASS | New runtime names are DdcTenantIngressAccessPolicy, DdcTenantIngressControlProperties, DdcTenantIngressScopeVO and the scope exception advice. |
| MC-VALID-001 | PASS | The original Controller/Service input constraints and DAO query validation remain. Stable key, format, actor and permission checks are stateful security invariants at the owned operations. |
| MC-MODEL-001 | PASS | Two immutable records carry trusted property values and query tuple. Table and business-key definitions are unchanged. |
| MC-CONVERT-001 | N/A | There are no new or revised business converters. The existing plan paths keep MapStruct conversion and change admission or query predicates. |
| MC-LOG-001 | PASS | Spring business components retain or add Slf4j. Scope rejection diagnostics include no YAML, token, identity or MDC values. Authorization failure uses the existing pre-render audit hook. |
| MC-BEAN-001 | PASS | The policy has an explicit bean name and final dependencies. Touched Spring service and repository injection uses Lombok and explicit Autowired. Operator assembly imports the named policy, and Boot property construction was tested. |
| MC-UTIL-001 | PASS | New logic uses JDK, Spring Security and existing framework APIs. The recorded test uses the configured ShardingSphere parser from the existing persistence dependency. |
| MC-JSON-001 | PASS | Existing external DTO/JSON mappings stay intact. The new denial uses the established ResultRecord wrapper and Jackson through MVC with no-store. |
| MC-TIME-001 | N/A | Scope admission and SQL filtering leave all timestamps, durations and clock semantics unchanged. |
| MC-CONFIG-001 | PASS | The configured owner uses a validated property bound across profiles with the existing Phase 2 default. The alternate owner integration fixture observed actual Boot binding. |
| MC-PATTERN-001 | PASS | One shared policy owns stable identity and permission decisions. Existing leaf services and the same repository statements apply those decisions directly. |
| MC-SCOPE-001 | PASS | Stage exact ordered Plan paths. Preserve sibling persistence, workflow, dependency review, historical Phase 2 inputs and environment changes. |
| MC-TEST-001 | PASS | Baseline RED, normal GREEN, focused mapper and PostgreSQL predicate evidence, strict Plan validator and scoped diff check. The producer verification is recorded below. |
| MC-BLOCKER-001 | PASS | The scope implementation has focused evidence through current local authority and protected SQL. The separately recorded broader baseline permission-suite findings and live catalog activation remain release-level boundaries. |

### Literal-rule review

| Literal rule | Result | Evidence |
| --- | --- | --- |
| Rule 1 | PASS | Role-named security policy, validated properties and immutable scope VO match file/package ownership. |
| Rule 2 | PASS | The existing config input contracts and data-shape checks remain authoritative. No duplicate Jakarta field validation is added. |
| Rule 3 | PASS | The immutable scope and properties are records. Existing BO/PO construction and converters remain in place. |
| Rule 4 | PASS | Named Spring services and repositories use final dependencies, Slf4j and Lombok-generated Autowired constructors. Existing deliberate qualifiers remain. |
| Rule 5 | PASS | Existing library dependencies only. JDK and already established framework mechanisms implement the scope. |
| Rule 6 | PASS | Stable denial status uses the existing ResultRecord transport. Resource metadata keeps exact API and OAuth meanings. There is no new persisted or wire enum. |
| Rule 7 | PASS | The same property binding is available in every profile. Its unchanged base default is shared with the current Phase 2 control identity. |
| Rule 9 | PASS | The shared authorization policy keeps this direct decision centralized, with no additional dispatcher, repository state or generic authorization bypass. |
| Rule 10 | N/A | No added or changed production time fields, clocks or conversions. |
| Rule 11 | PASS | The Admin keeps its traditional layers and existing Egon MP Starter. New predicates preserve tenant and active-row checks. There are no scope-owned schema or event changes. |

The effective contract acquired its authorized Phase 3 working-tree clarification during execution. Its §5 controlled tuple and actor permissions are unchanged. The added §5.1 sequencing and distinct task discriminator are owned by the parent integration Step. The resolved contract revision appears in the header.

### Permission producer and residual verification

- Clean offline producer verification used one build identity across Starter and Admin. It passed 81 focused tests with zero failures, errors or skips, including all 12 previously profile-skipped runtime tests and both Phase 2 HTTP cases. The aggregate catalog contains exactly the three dedicated codes within its ingress permission family. The executable JAR verifier emitted artifact evidence, and its locally verified JAR had SHA-256 `4c0a20e17505e658ac89c858b28cd36c07c9db48ce2b92405b7c762d5cb6e2fa`. See `/tmp/tianshu-phase3-scope-producer-clean-verify.log`.
- The first producer aggregation reused an old Starter fragment build ID and refused aggregation. A clean isolated reactor rebuilt all permission fragments with matching provenance and succeeded.
- The unchanged full producer coverage suite contains two pre-existing broader checks that fail when Phase 2 catalog metadata allows compilation. The independently isolated baseline exposed missing SI FIELD metadata on `DdcSiResourceResult.id` and a total-permission assertion expecting 12 versus the 22 baseline declarations. The scope candidate exposes the same SI FIELD-governance gap on `DdcSiReferenceResult.id` during its scan and publishes 25 total definitions after adding the three dedicated codes. The focused scope coverage and artifact verifier passed. These broader release-test findings remain for the original SI/catalog owners. See `/tmp/tianshu-phase3-scope-producer-baseline-coverage.log` and `/tmp/tianshu-phase3-scope-producer-green.log`.
- The verified local manifest supplies registration inputs. Environment-level permission publication, role assignment, live operator authorization, workflow execution and deployment acceptance remain runtime checks outside this Step.
- Temporary baseline and producer archives and the scratch RED test draft are removed after evidence capture. The PostgreSQL fixture and transient SQL are already disposed. The permanent regression is `DdcTenantIngressScopeIsolationTest` with the existing producer coverage suite. No repository scratch harness was added.
