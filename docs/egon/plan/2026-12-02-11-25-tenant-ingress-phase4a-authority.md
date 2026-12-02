# 天枢租户入口 Phase 4A 权威回执和快照退役

| Field | Value |
| --- | --- |
| Document | 2026-12-02-11-25-tenant-ingress-phase4a-authority.md |
| Template Version | 6 |
| Status | Review |
| Created | 2026-12-02 11:25 America/Puerto_Rico |
| Updated | 2026-12-02 12:02 America/Puerto_Rico |
| Owner | 天枢 Phase 4A 回执与持久化 |
| Repository | tianshu-service |
| Scope | 天枢当前发布权威、受控报告、阶段 CAS 与单向退役 |
| Source Requirement | 用户已批准 Phase 3 并显式授权 Phase 4A 源码和隔离验证 |
| Baseline Revision | 81a26ab7283c7bbc067b9d1c12f540b75b9a3614 |
| Implements Spec | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md) |
| Spec Status | Approved — Phase 1–3 交付已批准；当前仅授权 Phase 4A 源码、本机依赖与隔离验证，Phase 4B 未授权 |
| Spec Revision | 56f3b51 Phase 3交付，用户后续明确批准 Phase 4A 源码与隔离验证 |
| Effective Specs | [租户入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md)，[Phase 4A 实施协议](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase4a/contract.md) |
| Depends On Plans | [Phase 3 管理持久化](2026-12-02-04-00-tenant-ingress-phase3-persistence.md) |
| Supersedes | None |
| Superseded By | None |
| Related Plans | [Phase 3 工作流证据](2026-12-02-02-58-tenant-ingress-phase3-t08-persistence.md) |

## 1. Summary

在同一物理PRIMARY上完成窄发布查询、玉衡固定SERVICE报告、持久证据、聚合成功与历史退役。交付本地提交与可复算的隔离验收。

## 2. Target Spec and Effective Design

已接受的[入口契约](../../../../platform-deploy/docs/egon/spec/2026-12-02-tenant-ingress-phase0/contract.md)第2/4.2/6/7节、用户本轮的4A分段授权和[Phase 4前置手册](../../../../platform-deploy/evidence/pve-test/2026-12-02-tenant-ingress-phase3/phase4-prerequisites.md)。旧契约处的阶段状态为 Phase 3 已提交快照，明确以本聊天的新授权扩展至 Phase 4A。Phase 3保持真实owner接口、固定测试scope、三态feed、不变公开模板和不可变材料。真实Gateway、集群、数据库维护窗口、双租户运行验收归4B。

`resolve` 固定空JSON请求。返回 `issuedAt,environment,changeId,revision,attempt,state,requestDigest,targets`。每个目标为 `code,host,authHost,enabled,fence,applications,snapshot,prior`；applications严格使用portal/tianquan-jianshen/yuheng/tianshu内部码。snapshot含真实R、规范私有material、digest、状态；尚未封存或停用为空。prior含历史R、历史fence、digest、有效态、排空观察与最早退休时间。读取权威前没有当前发布时返回空目标和空head字段，不猜测配置。

`report` 使用 `reportId,changeId,revision,attempt,observedAt,action,targets,history`。动作定为 `FINALIZE,OBSERVE,STOP_RENEWAL,RETIRE`。每个目标为 `code,host,fence,digest,outcome,reasonCode,routes,services,probes`。Route证据为 `name,present,uid,revision,fence,digest,resourceVersion,generation,observedGeneration`。Service证据为 `service,serviceUid,resourceVersion,endpointSetDigest,readyInstanceIds,acks`。ACK 为 `nonce,instanceId,receiver,host,revision,digest,fence,remainingMillis,observedAt`。Probe 为 `kind,host,app,revision,digest,nonce,observedAt,outcome,statusCode,proofDigest`。DNS和TLS分别使用APP_DNS、APP_TLS、AUTH_DNS、AUTH_TLS（成功状态0，地址集与证书指纹摘要），其余类型为CONFIG、OIDC_DISCOVERY、OIDC_JWKS、DISABLED_APP、DISABLED_HOST和DISABLED_AUTH。CONFIG摘要须与同一safeJson输出的完整JS UTF-8响应一致。固定 Service 名包括 `tianshu-admin-tenant-entry,tianquan-jianshen-tenant-entry,tianquan-shoubing-tenant-entry,yaoguang-tenant-entry,yuheng-admin-tenant-entry`。终结必须精确覆盖同一head全部目标。已成功后，更新的同attempt漂移报告可单向标FAILED并保留不可变新证据，已SERVING快照不回退。UI重试递增attempt，旧观察不再写当前状态。历史命令指定单个历史绑定与当前实际route证据。逐项证据无机密，认证由固定部署凭证与网关探测限制完成。报告自身以PRIMARY时钟校验10秒，逐项探测最多60秒且固定到同一R/fence/digest，ACK最多15秒且在PRIMARY校验时仍有剩余单调租约。

历史停续租和退休分步提交。在观察已经提交的REVOKED后开始从数据库记时的18秒窗口（15秒租约加3秒批次），当前退役请求再以无旧R和排空探测守卫。退休仅离开实时保留容量，永久历史、材料和身份归属仍可被授权验证。

## 3. Effective Requirements and Acceptance

| Requirement | Source Spec section | Effective statement | Observable acceptance | Implementation impact |
| --- | --- | --- | --- | --- |
| PLAN-REQ-001 | §4.2 与4A用户条款 | 固定SERVICE从PRIMARY读取以上一笔已接收为准的当前desired、永久fence和材料。 | 无head为空，跨scope拒绝，disabled也包含历史和fence，失败或成功仍可对账。 | 固定Controller与只读权威查询。 |
| PLAN-REQ-002 | §2/4.2 与4A用户条款 | 存储真实ACK/route/probe逐项证据，仅全部目标实际完成后原子进入SERVING/SUCCESS。 | 两租户同次全通过产出两快照及任务成功；旧报告、缺ACK或故障不会成功。 | 有界DTO、验证、短事务、持久回执及UI投影。 |
| PLAN-REQ-003 | §4.2/§5.1 | 失败有逐项原因，现UI对当前同R失败重试并保护成功owner回执。 | 旧attempt无效；同报告精确重放幂等；重新尝试成功能够复用已持久化owner。 | CAS与不可变attempt证据，阻止晚到owner写。 |
| PLAN-REQ-004 | §4.2、4A容量退役 | 先停止旧R，已提交观察后排空，再受管标记历史退休与释放容量。 | 18秒之前、仍引用/当前版本/旧fence退役均拒绝；已退出容量的known仍可恢复完整feed。 | 追加DDL尾版本、mapper、有界scope和两阶段时间观察。 |
| PLAN-REQ-005 | 用户4A边界、§6/7 | 受管SQL按物理PRIMARY、同版本兼容，保留旧制品/候选及按仓本地提交。 | 14版以前逐字节不改，空库和14→15续跑、作用域及真实PG通过。 | 源码与隔离回执，无部署写入。 |

## 4. Implementation Strategy and Dependency Order

用同一受控文档配置行序列化接收、旧回调、报告与历史变化。实际网络证据由玉衡获取，天枢按准确范围和数据时间核验。只读resolve选短REPEATABLE READ避免任务和材料不属于同一已接受head。report使用固定命令和当前数据 CAS。候选接纳探测由Starter并行计划承接，快照正常状态仍保持PREPARED至最终事务。

### 4.5 Spec Simplicity and Implementation-necessity Audit

| Spec element | Spec necessity verdict/section | Current repository evidence | Direct/reuse alternative | Interaction/implementation cost | Plan decision |
| --- | --- | --- | --- | --- | --- |
| 权威当前head | Required §4.2 | feed有期限/应用范围但无desired、已停用意图和工单尝试 | 直接复用当前已接收文档、intent和runtime material | 两条固定私有接口 | 新动作附着到已批准发布链 |
| 可审计终结 | Required §4.2 | step table永久回执，任务targets限制32 | 一attempt使用immutable ROUTE_GATE step结果并保留同一worker | 同PRIMARY，限量100个目标 | 复用现有持久化和UI |
| 退役排空 | Required §4.2 和用户4A | 不可变快照和永久唯一键；旧r继续续租 | 在原表新增生命周期字段，无新数据库和业务表 | 一条DDL，无新拓扑 | 保留原材料的单向退出 |

### 4.6 Change-unit Dependency Matrix

| Change unit | Requirements | Proof/RED point | Prerequisites | Step |
| --- | --- | --- | --- | --- |
| authority与相同PRIMARY终结 | PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003 | 旧源码无终结CAS及真实报告入口；先执行尾版本的RED | Phase3 owners和校验已提交。 | Step 1 |
| 受管退役与旧known兼容 | PLAN-REQ-004, PLAN-REQ-005 | 现schema拒绝退休且仍按全部快照计数 | 原守卫、Egon DDL和租约三态。 | Step 1 |
| 未观测旧 Route 的排空 | PLAN-REQ-002, PLAN-REQ-004 | 已归属旧 Route 可能没有 Gateway 条件 | Step 1的完整资源清单、隔离PRIMARY和发布门禁。 | Step 2 |

### 4.7 Java, Spring, and Egon-COLA Implementation Standards

| Concern | Current repository evidence | Effective Spec decision | Planned implementation consequence | Owning Steps/checks |
| --- | --- | --- | --- | --- |
| 三层/CQE | 传统controller/service/mapper，原有Outbox event和管理仓库 | 外部网络事务外，主库为权威 | Query只读、report单事务，现事件格式不变 | Step 1 MC-ARCH-001 |
| Jakarta/Boot Jackson | 已有关联的JSON限制、ValidationUtils及精确认证过滤链 | 固定Scope请求、严格证据 | 限量、重复/未知键拒绝、不可变DTO、明确字符串ID和UTC | Step 1 MC-VALID-001 |
| 受管DDL与模型 | 受管manifest历史约束、MP地方写事务 | 原版原始材料及归属不可变 | 单向生命周期与原锁，不另建凭证存储或通用工作流 | Step 1 MC-REUSE-001 |

#### Capability reuse ledger

| Need | Candidates inspected | Exact evidence | Fit/gap | Decision | Added dependency/custom code | Owning Step/check |
| --- | --- | --- | --- | --- | --- | --- |
| Primary reads/writes | Egon MP与Spring TransactionTemplate | DdcTenantIngressSnapshotRepositoryImpl使用同连接 `pg_is_in_recovery` | 可为新入口做事务内时钟及角色验证 | 复用 | 不加依赖 | Step 1 MC-DEP-001 |
| Security | IdpBearerAuthenticationFilter和TokenAuditProofBO | DdcTenantIngressSecurityConfiguration与DdcTenantIngressProperties | 能明确区分snapshot与publisher固定caller | 复用现有窄路径策略 | 不加依赖 | Step 1 MC-REUSE-001 |
| Material and event | Spring Boot Jackson、TenantIngressMaterialCodec、原TransactionalOutbox | DdcTenantIngressAcceptedMaterialReader及现持久owner步骤 | 现有codec与消息通道满足 | 复用 | 不加依赖 | Step 1 MC-JSON-001 |

### 4.8 User-mandated Java Rule Implementation Matrix

| Literal rule | Spec source | Repository evidence | Exact files and order | Implementation obligations | Validation gate | Steps | Status/blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Rule 1 | §4.2 和§6/7 | 保留精确Controller/Service、Repository、Mapper、PO、DTO及不可变Result命名；每类只承担一个协议或状态责任。 | §5 和§7 精确路径 | 保留精确Controller/Service、Repository、Mapper、PO、DTO及不可变Result命名；每类只承担一个协议或状态责任。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 2 | §4.2 和§6/7 | 单一Controller owning input校验 Jakarta嵌套与原Spring过滤链；事务只验证权威状态。 | §5 和§7 精确路径 | 单一Controller owning input校验 Jakarta嵌套与原Spring过滤链；事务只验证权威状态。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 3 | §4.2 和§6/7 | 既有普通PO保留Lombok/EgonModel，出入参为不可变 DTO/Result；复用既有MapStruct，不新增任意转换器。 | §5 和§7 精确路径 | 既有普通PO保留Lombok/EgonModel，出入参为不可变 DTO/Result；复用既有MapStruct，不新增任意转换器。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 4 | §4.2 和§6/7 | Stable Bean为显式名称，依赖字段final，Slf4j与RequiredArgsConstructor onConstructor 使用Autowired；使用明确Qualifier。 | §5 和§7 精确路径 | Stable Bean为显式名称，依赖字段final，Slf4j与RequiredArgsConstructor onConstructor 使用Autowired；使用明确Qualifier。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 5 | §4.2 和§6/7 | 仅JDK、Spring Boot Jackson/Validation及现有Egon设施，不新增任何坐标或工具。 | §5 和§7 精确路径 | 仅JDK、Spring Boot Jackson/Validation及现有Egon设施，不新增任何坐标或工具。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 6 | §4.2 和§6/7 | JSON字符串的ID/R/fence、明确状态码及UTC；仓库约束保留应用状态字符串，禁止ordinal。 | §5 和§7 精确路径 | JSON字符串的ID/R/fence、明确状态码及UTC；仓库约束保留应用状态字符串，禁止ordinal。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 7 | §4.2 和§6/7 | 同一结构的固定属性声明，新增publisher callers默认空；现有环境值、scope和旧profile保持。 | §5 和§7 精确路径 | 同一结构的固定属性声明，新增publisher callers默认空；现有环境值、scope和旧profile保持。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 9 | §4.2 和§6/7 | 请求生命周期和最终证据以窄状态转换/验证策略承载，现有owner步骤可以复用。 | §5 和§7 精确路径 | 请求生命周期和最终证据以窄状态转换/验证策略承载，现有owner步骤可以复用。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 10 | §4.2 和§6/7 | 以Instant/Duration建模，使用PRIMARY同连接时钟和UTC边界，旧任务completedAt现显式UTC转换。 | §5 和§7 精确路径 | 以Instant/Duration建模，使用PRIMARY同连接时钟和UTC边界，旧任务completedAt现显式UTC转换。 | §8与最终逐项检查 | Step 1 | PASS |
| Rule 11 | §4.2 和§6/7 | 保持现有三层、Egon MP和受管DDL；变更history单向，现有event仍经TransactionalOutbox。 | §5 和§7 精确路径 | 保持现有三层、Egon MP和受管DDL；变更history单向，现有event仍经TransactionalOutbox。 | §8与最终逐项检查 | Step 1 | PASS |

### 4.9 Time semantics and conversion contract

Time contract: Required

| Time ID | Fields/symbols | Semantics | Java/runtime type | Storage policy | Wire policy | Business zone source | Display zone source | Boundary / DST rules | Precision / Clock | Compatibility | Verification |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| TIME-001 | issuedAt, observedAt, drainObservedAt, retiredAt | Occurred instant | Instant | UTC instant | UTC Z | UTC，不引入本地日历 | HTTP wire和UI复用原UTC字段 | 以已提交REVOKED观察起点；真实SELECT时钟，禁止客户端时间提前退役 | timestamptz微秒；命令和主库校验证据窗口 | 既有任务LocalDateTime明确按UTC映射；保持已有效租约各自单调剩余 | Step 1 TEST-002 TEST-003 |
| TIME-002 | drainNotBefore与proof freshness | Duration | Duration | Not persisted | Internal | UTC即时采样及单调租约 | 不在客户端重新计时 | 15秒租约加3秒执行裕量；不依赖自然日或DST | Java Duration与PRIMARY观测 | 公开feed的租约和时限保持 | Step 1 TEST-003 |

## 5. Change File Tree

- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcTianshuDdlContractTest.java` — `tenant ingress tail and topology assertions`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java` — `真实隔离PRIMARY工作流及route authority`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java` — `managed initialization contract`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java` — `managed initialization contract`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgradeTest.java` — `显式14→15实库升级与幂等`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressHttpTest.java` — `真实精确SERVICE过滤链`
- CREATE `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressRoutePublicationTest.java` — `证据和状态机测试`
- CREATE `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_003__tianshu_tenant_ingress_route_publication.sql` — `既有desired和snapshot守卫`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/repository-manifest.json` — `第15项脚本与摘要`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcDatabaseReadyValidator.java` — `validateTenantIngressTables`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcPersistenceMigrationCli.java` — `manifestForMode历史前缀选择`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressSnapshotPO.java` — `DdcTenantIngressSnapshotPO`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressLeaseRowBO.java` — `DdcTenantIngressLeaseRowBO`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressSnapshotMapper.xml` — `selectAuthorityBatch`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressSnapshotRepository.java` — `primaryObservedAt/readPrimaryBatch`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressSnapshotRepositoryImpl.java` — `事务内 SELECT PostgreSQL角色/时钟`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseService.java` — `resolve/authorityBatch/state`
- MODIFY `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseServiceTest.java` — `退役known及容量回归`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java` — `命名snapshot历史读和CAS写`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml` — `snapshot和task固定SQL`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java` — `历史snapshot BO与专用状态方法`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java` — `短事务内CAS与现有HeadFence`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/dto/DdcTenantIngressRoutePublicationDTO.java` — `ResolveResult、CurrentTargetResult、SnapshotResult、PriorRevisionResult、ReportCommand、TargetReportDTO、RouteResult、ServiceAckDTO、ProbeResult、ReportResult`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProperties.java` — `Publisher scope与caller映射`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressRoutePublicationConfiguration.java` — `route READ/WRITE transactionTemplates`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressSecurityConfiguration.java` — `精确publisher安全链`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressGateEvidenceValidator.java` — `route、service ACK和probe证明的必选集合策略`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressRoutePublicationService.java` — `resolve和report两种入口、FINALIZE/OBSERVE/STOP_RENEWAL/RETIRE工作流`
- CREATE `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressRoutePublicationController.java` — `两个固定POST映射与权限元数据`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningService.java` — `withCurrent和projectProgress`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java` — `retry当前任务与结果计数`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressTaskProjection.java` — `当前attempt的逐项时间和状态`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressDesiredPO.java` — `SUCCESS读取与DDL状态对齐`
- MODIFY `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressConfigController.java` — `公开JS按已捕获快照回显digest`
- CREATE `docs/egon/plan/2026-12-02-11-25-tenant-ingress-phase4a-authority.md` — `本执行计划和实测回执`

## 6. Prerequisites, Constraints, and Plan Clarifications

本机 Java 25、当前缓存依赖，禁联网安装。复用真实PostgreSQL夹具并只访问明确建在127.0.0.1的一次性数据库。测试输入为虚拟租户、合成的Route/EndpointSlice和固定SERVICE夹具；实际入站受现有严格审计。配置优先使用既有平行候选引用，不在本仓预填真实部署参数。本仓接入probe-only结果，但不负责Starter拨测认证、玉衡K8s或部署。历史排空保持范围数据、相同PRIMARY和现UI DTO形状，验收对象为操作成功前已核对同一revision/fence的所有实际实例和拨测证据，不能把探测布尔值、事件或旧回调作为授权。

## 7. Ordered File-by-file Implementation Steps

### Step 1 — 天枢同PRIMARY发布报告与历史退役

- Requirements: PLAN-REQ-001, PLAN-REQ-002, PLAN-REQ-003, PLAN-REQ-004, PLAN-REQ-005
- Dependencies: Phase 3 已提交的持久化、Worker和lease配置；玉衡及Starter通过父任务同步固定私有DTO。
- Baseline state: 精确HEAD `81a26ab7283c7bbc067b9d1c12f540b75b9a3614`、14受管脚本、无Gateway报告链；Stage 3源码保留。
- Observable outcome: 可信报告封存实测证据并推进对应当前R，失败可重试和有界停续租退役，不出现陈旧成功。
- End state: 相同PRIMARY原子聚合、有界查询、有限精确授权、可重复受管DDL及持久回执，Plan与实现精确提交。
- Test-first gate: Required；先落本计划列出的首项DDL不变和第15版断言并在隔离基线捕获缺能力的RED，随后以Java/PG压力和边界测试完成其余证明。
- Manual Checks: MC-ARCH-001, MC-REUSE-001, MC-DEP-001, MC-NAME-001, MC-VALID-001, MC-MODEL-001, MC-CONVERT-001, MC-LOG-001, MC-BEAN-001, MC-UTIL-001, MC-JSON-001, MC-TIME-001, MC-CONFIG-001, MC-PATTERN-001, MC-SCOPE-001, MC-TEST-001, MC-BLOCKER-001
- Literal Rules: Rule 1, Rule 2, Rule 3, Rule 4, Rule 5, Rule 6, Rule 7, Rule 9, Rule 10, Rule 11
- Ordered files:

#### File 1 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcTianshuDdlContractTest.java`

- Purpose: 先增加第15版和无拓扑变更的验证。固定历史14个版本路径/摘要、尾脚本SHA、retire guard、SUCCESS状态、保持现有路由。
- Symbols: `tenant ingress tail and topology assertions`。
- Repository evidence: 现有断言固定第14个管理脚本、三条固定逻辑路由和历史校验。
- Dependencies and consumers: 第15条受管DDL、启动校验。
- Why now: 先固定RED和客观收敛条件。
- Contract/signature changes: 先增加第15版和无拓扑变更的验证。固定历史14个版本路径/摘要、尾脚本SHA、retire guard、SUCCESS状态、保持现有路由。
- Input/output and state mapping: 先增加第15版和无拓扑变更的验证。固定历史14个版本路径/摘要、尾脚本SHA、retire guard、SUCCESS状态、保持现有路由。
- Required change: 先增加第15版和无拓扑变更的验证。固定历史14个版本路径/摘要、尾脚本SHA、retire guard、SUCCESS状态、保持现有路由。
- Error and edge behavior: 在81a26ab实测目标断言因仅有14版而失败，不能用编译失败当目标RED。
- Standards impact: MC-TEST-001 MC-MODEL-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 第15条受管DDL、启动校验具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`

- Purpose: 增加双租户PREPARED、缺证据阻断、真实终结事务、失败回执/重试、旧尝试、排空起点与历史退役；加入SELECT约束造成的第二目标写失败并检验整笔事务回滚。
- Symbols: `真实隔离PRIMARY工作流及route authority`。
- Repository evidence: 现有夹具由受管CLI初始化，严格loopback、真实MP及同PRIMARY Outbox。
- Dependencies and consumers: authority resolve/report和原有UI retry。
- Why now: 先固定RED和客观收敛条件。
- Contract/signature changes: 增加双租户PREPARED、缺证据阻断、真实终结事务、失败回执/重试、旧尝试、排空起点与历史退役；加入SELECT约束造成的第二目标写失败并检验整笔事务回滚。
- Input/output and state mapping: 增加双租户PREPARED、缺证据阻断、真实终结事务、失败回执/重试、旧尝试、排空起点与历史退役；加入SELECT约束造成的第二目标写失败并检验整笔事务回滚。
- Required change: 增加双租户PREPARED、缺证据阻断、真实终结事务、失败回执/重试、旧尝试、排空起点与历史退役；加入SELECT约束造成的第二目标写失败并检验整笔事务回滚。
- Error and edge behavior: 观察先证实REVOKED提交，再用PostgreSQL证据验证18秒之前拒绝。覆盖并行重放和迟到回执；测试数据只用自建数据库。
- Standards impact: MC-TEST-001 MC-TIME-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: authority resolve/report和原有UI retry具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 3 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`

- Purpose: 更新从现fresh baseline选择的真实应用脚本计数并验证新增scope。
- Symbols: `managed initialization contract`。
- Repository evidence: 现真实MP库fixture固定11条fresh应用计数。
- Dependencies and consumers: V20261202_003 附加受管版本。
- Why now: 先固定RED和客观收敛条件。
- Contract/signature changes: 更新从现fresh baseline选择的真实应用脚本计数并验证新增scope。
- Input/output and state mapping: 更新从现fresh baseline选择的真实应用脚本计数并验证新增scope。
- Required change: 更新从现fresh baseline选择的真实应用脚本计数并验证新增scope。
- Error and edge behavior: 永远保持Phase3受管版本与历史。
- Standards impact: MC-ARCH-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: V20261202_003 附加受管版本具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 4 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`

- Purpose: 按实际manifest重新确认历史脚本和正常scope硬拒绝。
- Symbols: `managed initialization contract`。
- Repository evidence: 原真实MP/PRIMARY fixture固定版本清单。
- Dependencies and consumers: V20261202_003及退役兼容SQL。
- Why now: 先固定RED和客观收敛条件。
- Contract/signature changes: 按实际manifest重新确认历史脚本和正常scope硬拒绝。
- Input/output and state mapping: 按实际manifest重新确认历史脚本和正常scope硬拒绝。
- Required change: 按实际manifest重新确认历史脚本和正常scope硬拒绝。
- Error and edge behavior: 永远保持Phase2安全和原ready场景。
- Standards impact: MC-ARCH-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: V20261202_003及退役兼容SQL具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 5 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgradeTest.java`

- Purpose: 用已校验的Phase3旧前缀继续运行拓扑迁移及回读，续走第15版同拓扑和历史checksum校验，重跑幂等。
- Symbols: `显式14→15实库升级与幂等`。
- Repository evidence: 现有管理拓扑升级用完整manifest即为旧14尾。
- Dependencies and consumers: 现迁移CLI的历史mode与同拓扑append。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 用已校验的Phase3旧前缀继续运行拓扑迁移及回读，续走第15版同拓扑和历史checksum校验，重跑幂等。
- Input/output and state mapping: 用已校验的Phase3旧前缀继续运行拓扑迁移及回读，续走第15版同拓扑和历史checksum校验，重跑幂等。
- Required change: 用已校验的Phase3旧前缀继续运行拓扑迁移及回读，续走第15版同拓扑和历史checksum校验，重跑幂等。
- Error and edge behavior: 不把003算入002旧指纹。真实备库不参与。
- Standards impact: MC-ARCH-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 现迁移CLI的历史mode与同拓扑append具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 6 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressHttpTest.java`

- Purpose: 增加publisher资格/作用域、错env、普通用户、同snapshot client以及18128访问拒绝，验证旧feed不受影响。
- Symbols: `真实精确SERVICE过滤链`。
- Repository evidence: 现有MockMvc覆盖snapshot scope/旧入口/审计。
- Dependencies and consumers: route controller、固定SERVICE凭据。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 增加publisher资格/作用域、错env、普通用户、同snapshot client以及18128访问拒绝，验证旧feed不受影响。
- Input/output and state mapping: 增加publisher资格/作用域、错env、普通用户、同snapshot client以及18128访问拒绝，验证旧feed不受影响。
- Required change: 增加publisher资格/作用域、错env、普通用户、同snapshot client以及18128访问拒绝，验证旧feed不受影响。
- Error and edge behavior: JSON duplicate、未知字段、错误类型和过量输入拒绝；SERVICE审计不因路由助手省略。
- Standards impact: MC-VALID-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: route controller、固定SERVICE凭据具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 7 — `CREATE stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressRoutePublicationTest.java`

- Purpose: 覆盖Route/ACK/probe集合不完整、无ready端点、重复Pod/ACK、过期观察、错元组、同报告精确重放和等ID异内容冲突。
- Symbols: `证据和状态机测试`。
- Repository evidence: 既有定向测试用固定Clock和真实Jackson验证step和canonical材料。
- Dependencies and consumers: gate validator、route authority服务。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 覆盖Route/ACK/probe集合不完整、无ready端点、重复Pod/ACK、过期观察、错元组、同报告精确重放和等ID异内容冲突。
- Input/output and state mapping: 覆盖Route/ACK/probe集合不完整、无ready端点、重复Pod/ACK、过期观察、错元组、同报告精确重放和等ID异内容冲突。
- Required change: 覆盖Route/ACK/probe集合不完整、无ready端点、重复Pod/ACK、过期观察、错元组、同报告精确重放和等ID异内容冲突。
- Error and edge behavior: 定向 tests 显式区分当前change/R/attempt和按配置映射的owner。验证规范响应的所有ID为字符串。
- Standards impact: MC-JSON-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: gate validator、route authority服务具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 8 — `CREATE stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_003__tianshu_tenant_ingress_route_publication.sql`

- Purpose: 扩desired到SUCCESS及当前证据可见的漂移SUCCESS→FAILED，保留P/F/SUPERSEDED转换，新增snapshot UTC排空观察和单向退役两字段；成功状态与旧可续租行生命周期独立。
- Symbols: `既有desired和snapshot守卫`。
- Repository evidence: 第13和14版固定历史，已有不可变触发器和唯一键。
- Dependencies and consumers: Admin及Publisher startup readiness。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 扩desired到SUCCESS及当前证据可见的漂移SUCCESS→FAILED，保留P/F/SUPERSEDED转换，新增snapshot UTC排空观察和单向退役两字段；成功状态与旧可续租行生命周期独立。
- Input/output and state mapping: 扩desired到SUCCESS及当前证据可见的漂移SUCCESS→FAILED，保留P/F/SUPERSEDED转换，新增snapshot UTC排空观察和单向退役两字段；成功状态与旧可续租行生命周期独立。
- Required change: 扩desired到SUCCESS及当前证据可见的漂移SUCCESS→FAILED，保留P/F/SUPERSEDED转换，新增snapshot UTC排空观察和单向退役两字段；成功状态与旧可续租行生命周期独立。
- Error and edge behavior: 保持DELETE禁止、不可变digest/material/identity、禁止旧态复活，需已提交REVOKED后才记排空起点，先经18秒再可标记退役。通过同一Managed DDL runner。
- Standards impact: MC-ARCH-001 MC-MODEL-001 MC-TIME-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: Admin及Publisher startup readiness具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 9 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/repository-manifest.json`

- Purpose: 追加第15项版本、classpath路径与SHA-256。
- Symbols: `第15项脚本与摘要`。
- Repository evidence: 现manifest14项及freshBaseline 20261018_001。
- Dependencies and consumers: 原有Egon Runner、现有Phase3迁移制品。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 追加第15项版本、classpath路径与SHA-256。
- Input/output and state mapping: 追加第15项版本、classpath路径与SHA-256。
- Required change: 追加第15项版本、classpath路径与SHA-256。
- Error and edge behavior: 历史顺序、旧SHA、freshBaseline及物理拓扑全部按原值。
- Standards impact: MC-DEP-001 MC-SCOPE-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 原有Egon Runner、现有Phase3迁移制品具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 10 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcDatabaseReadyValidator.java`

- Purpose: 按manifest是否含第15版确认新增排空/退役字段，现有旧前缀仍使用当前的精确列检查。
- Symbols: `validateTenantIngressTables`。
- Repository evidence: 现readiness逐列比较Phase2/3快照物理列。
- Dependencies and consumers: 真实启动和独立命令initialize/validate。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 按manifest是否含第15版确认新增排空/退役字段，现有旧前缀仍使用当前的精确列检查。
- Input/output and state mapping: 按manifest是否含第15版确认新增排空/退役字段，现有旧前缀仍使用当前的精确列检查。
- Required change: 按manifest是否含第15版确认新增排空/退役字段，现有旧前缀仍使用当前的精确列检查。
- Error and edge behavior: 防止历史未应用或新列缺失时进入运行。守卫保持启用，检查新增字段类型与NULL约束。
- Standards impact: MC-ARCH-001 MC-VALID-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 真实启动和独立命令initialize/validate具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 11 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcPersistenceMigrationCli.java`

- Purpose: 将管理拓扑模式固定为历史14前缀，读取完整15仍仅对此模式做原两个指纹历史提升，initialize另行追加003。
- Symbols: `manifestForMode历史前缀选择`。
- Repository evidence: 旧五种mode已有精确前置版本数，002此前等于完整14尾。
- Dependencies and consumers: 旧模式与initialize/validate。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 将管理拓扑模式固定为历史14前缀，读取完整15仍仅对此模式做原两个指纹历史提升，initialize另行追加003。
- Input/output and state mapping: 将管理拓扑模式固定为历史14前缀，读取完整15仍仅对此模式做原两个指纹历史提升，initialize另行追加003。
- Required change: 将管理拓扑模式固定为历史14前缀，读取完整15仍仅对此模式做原两个指纹历史提升，initialize另行追加003。
- Error and edge behavior: manifest无法覆盖真实历史即原错误；不加入新运行DDL步骤或修改已有SQL。
- Standards impact: MC-ARCH-001 MC-REUSE-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 旧模式与initialize/validate具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 12 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressSnapshotPO.java`

- Purpose: 增加两个可空Instant字段映射PostgreSQL timestamptz。
- Symbols: `DdcTenantIngressSnapshotPO`。
- Repository evidence: 现EgonModel与Lombok类，已有material/state/fence。
- Dependencies and consumers: 管理Mapper快照投影。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 增加两个可空Instant字段映射PostgreSQL timestamptz。
- Input/output and state mapping: 增加两个可空Instant字段映射PostgreSQL timestamptz。
- Required change: 增加两个可空Instant字段映射PostgreSQL timestamptz。
- Error and edge behavior: 原材料/身份/UUID无修改，退役字段不能经默认路径更新。
- Standards impact: MC-MODEL-001 MC-TIME-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 管理Mapper快照投影具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 13 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressLeaseRowBO.java`

- Purpose: 增加retired固定只读属性，保留原构造兼容便于旧fixture。
- Symbols: `DdcTenantIngressLeaseRowBO`。
- Repository evidence: 现构造器使用永久host、revision/fence、digest、material。
- Dependencies and consumers: 原租约Mapper和校验器。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 增加retired固定只读属性，保留原构造兼容便于旧fixture。
- Input/output and state mapping: 增加retired固定只读属性，保留原构造兼容便于旧fixture。
- Required change: 增加retired固定只读属性，保留原构造兼容便于旧fixture。
- Error and edge behavior: 布尔值独立于EgonModel deleted_at和公开三态，禁用终态无材料。
- Standards impact: MC-MODEL-001 MC-JSON-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 原租约Mapper和校验器具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 14 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressSnapshotMapper.xml`

- Purpose: 受限增量读取已请求且原范围允许的retired，正常候选排除retired；用单次PRIMARY查询和边界上限。
- Symbols: `selectAuthorityBatch`。
- Repository evidence: 目前SQL仅匹配有效候选或客户端精确known，并含租户/应用范围技术保护。
- Dependencies and consumers: DdcTenantIngressSnapshotRepository。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 受限增量读取已请求且原范围允许的retired，正常候选排除retired；用单次PRIMARY查询和边界上限。
- Input/output and state mapping: 受限增量读取已请求且原范围允许的retired，正常候选排除retired；用单次PRIMARY查询和边界上限。
- Required change: 受限增量读取已请求且原范围允许的retired，正常候选排除retired；用单次PRIMARY查询和边界上限。
- Error and edge behavior: 未知/跨app仍拒绝，retired不会自行进入正常发布集合，动态参数仍绑定。
- Standards impact: MC-REUSE-001 MC-VALID-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: DdcTenantIngressSnapshotRepository具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 15 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressSnapshotRepository.java`

- Purpose: 暴露事务内PRIMARY观察时间，供读取签发和单向退役使用。
- Symbols: `primaryObservedAt/readPrimaryBatch`。
- Repository evidence: 现readPrimaryBatch已有真实PRIMARY契约。
- Dependencies and consumers: 新route查询和命令、原feed。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 暴露事务内PRIMARY观察时间，供读取签发和单向退役使用。
- Input/output and state mapping: 暴露事务内PRIMARY观察时间，供读取签发和单向退役使用。
- Required change: 暴露事务内PRIMARY观察时间，供读取签发和单向退役使用。
- Error and edge behavior: 一律从原物理PRIMARY连接读取，不允许查询提交后在另一个来源计算。
- Standards impact: MC-ARCH-001 MC-TIME-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 新route查询和命令、原feed具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 16 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressSnapshotRepositoryImpl.java`

- Purpose: 复用同连接角色校验，返回PostgreSQL UTC观察时点，给只读/写事务调用并应用Spring超时。
- Symbols: `事务内 SELECT PostgreSQL角色/时钟`。
- Repository evidence: DataSourceUtils与pg_is_in_recovery已用在readPrimaryBatch。
- Dependencies and consumers: 新route事务和租约。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 复用同连接角色校验，返回PostgreSQL UTC观察时点，给只读/写事务调用并应用Spring超时。
- Input/output and state mapping: 复用同连接角色校验，返回PostgreSQL UTC观察时点，给只读/写事务调用并应用Spring超时。
- Required change: 复用同连接角色校验，返回PostgreSQL UTC观察时点，给只读/写事务调用并应用Spring超时。
- Error and edge behavior: 要求已存在实际事务并拒绝备库或无数据。继续通过MP mapper读取业务数据。
- Standards impact: MC-REUSE-001 MC-TIME-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 新route事务和租约具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 17 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseService.java`

- Purpose: 内部读取可包含限量scoped退休known，验证原范围并发送协议允许的拒绝或省略证明，正常输出仍是完整且不超过1000。
- Symbols: `resolve/authorityBatch/state`。
- Repository evidence: 旧严格inScope要求known全部被授权且完整响应不超过1000。
- Dependencies and consumers: 已有Starter客户端。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 内部读取可包含限量scoped退休known，验证原范围并发送协议允许的拒绝或省略证明，正常输出仍是完整且不超过1000。
- Input/output and state mapping: 内部读取可包含限量scoped退休known，验证原范围并发送协议允许的拒绝或省略证明，正常输出仍是完整且不超过1000。
- Required change: 内部读取可包含限量scoped退休known，验证原范围并发送协议允许的拒绝或省略证明，正常输出仍是完整且不超过1000。
- Error and edge behavior: 不可接受未知键或泄露跨应用退休身份。不改feed入口响应名/租约起止和现有三态。
- Standards impact: MC-VALID-001 MC-JSON-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 已有Starter客户端具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 18 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseServiceTest.java`

- Purpose: 新增 known retired恢复和未授权拒绝，正常1000完整、超限失败关闭、403负向。
- Symbols: `退役known及容量回归`。
- Repository evidence: 现租约测试验证scope和真实签发时间。
- Dependencies and consumers: 租约服务与候选客户端的输入边界。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 新增 known retired恢复和未授权拒绝，正常1000完整、超限失败关闭、403负向。
- Input/output and state mapping: 新增 known retired恢复和未授权拒绝，正常1000完整、超限失败关闭、403负向。
- Required change: 新增 known retired恢复和未授权拒绝，正常1000完整、超限失败关闭、403负向。
- Error and edge behavior: 断同步不产生新的租约；retired digest/material授权按原scope。
- Standards impact: MC-TEST-001 MC-JSON-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 租约服务与候选客户端的输入边界具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 19 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`

- Purpose: 增加窄类型读历史、锁目标和历史、promote/revoke/observe/retire更新，以及允许SUCCESS的终态CAS。
- Symbols: `命名snapshot历史读和CAS写`。
- Repository evidence: 现Mapper已有选择/插入PREPARED与taskCAS，技术上下文带owner/actor/time。
- Dependencies and consumers: ManagementRepository。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 增加窄类型读历史、锁目标和历史、promote/revoke/observe/retire更新，以及允许SUCCESS的终态CAS。
- Input/output and state mapping: 增加窄类型读历史、锁目标和历史、promote/revoke/observe/retire更新，以及允许SUCCESS的终态CAS。
- Required change: 增加窄类型读历史、锁目标和历史、promote/revoke/observe/retire更新，以及允许SUCCESS的终态CAS。
- Error and edge behavior: 禁止通用状态字符串任意改路由；所有写参数含scope及原版本。
- Standards impact: MC-NAME-001 MC-MODEL-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: ManagementRepository具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 20 — `MODIFY stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`

- Purpose: 选择当前R及有界历史，CAS只更新确切row+digest+fence。受管退休后容量排除该行；target/ack/fail counters及completedAt落库；保持原targets为空。
- Symbols: `snapshot和task固定SQL`。
- Repository evidence: 现按owner和binding关联，TaskFence含kind/状态/版本。
- Dependencies and consumers: authority短PRIMARY事务与旧worker。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 选择当前R及有界历史，CAS只更新确切row+digest+fence。受管退休后容量排除该行；target/ack/fail counters及completedAt落库；保持原targets为空。
- Input/output and state mapping: 选择当前R及有界历史，CAS只更新确切row+digest+fence。受管退休后容量排除该行；target/ack/fail counters及completedAt落库；保持原targets为空。
- Required change: 选择当前R及有界历史，CAS只更新确切row+digest+fence。受管退休后容量排除该行；target/ack/fail counters及completedAt落库；保持原targets为空。
- Error and edge behavior: 当前行和未排空行失败。有效锁顺序配置再任务再intent再snapshot。原物理SQL与历史保持；使用已参数化SQL。
- Standards impact: MC-ARCH-001 MC-SCOPE-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: authority短PRIMARY事务与旧worker具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 21 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`

- Purpose: 发布物料只暴露有界持久投影；增加专用promotion、stopRenewal、observation、retire、finishRouteTask签名。
- Symbols: `历史snapshot BO与专用状态方法`。
- Repository evidence: 已有写事务owner、intent、step、desired和task接口。
- Dependencies and consumers: 新route authority与原任务查询。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 发布物料只暴露有界持久投影；增加专用promotion、stopRenewal、observation、retire、finishRouteTask签名。
- Input/output and state mapping: 发布物料只暴露有界持久投影；增加专用promotion、stopRenewal、observation、retire、finishRouteTask签名。
- Required change: 发布物料只暴露有界持久投影；增加专用promotion、stopRenewal、observation、retire、finishRouteTask签名。
- Error and edge behavior: 接受无身份时只能从永久intent读fence；无绑定和不存在的快照需区分。
- Standards impact: MC-NAME-001 MC-VALID-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 新route authority与原任务查询具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 22 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`

- Purpose: 复用原writeContext及row版本，核对binding真实id/fence，联结精确R/digest，当前SUCCESS历史查询/退役不放开owner步骤。
- Symbols: `短事务内CAS与现有HeadFence`。
- Repository evidence: 现实现按租户解析和requireExpectedHead，避免外部网络事务。
- Dependencies and consumers: 原编排、query与新route authority。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 复用原writeContext及row版本，核对binding真实id/fence，联结精确R/digest，当前SUCCESS历史查询/退役不放开owner步骤。
- Input/output and state mapping: 复用原writeContext及row版本，核对binding真实id/fence，联结精确R/digest，当前SUCCESS历史查询/退役不放开owner步骤。
- Required change: 复用原writeContext及row版本，核对binding真实id/fence，联结精确R/digest，当前SUCCESS历史查询/退役不放开owner步骤。
- Error and edge behavior: 未知commit后按持久回执重查；0行或跨租户/旧R冲突失败。
- Standards impact: MC-ARCH-001 MC-VALID-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 原编排、query与新route authority具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 23 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/dto/DdcTenantIngressRoutePublicationDTO.java`

- Purpose: 声明私有 wire 的逐字段有界校验和稳定状态码，集合副本，UTC时间。
- Symbols: `ResolveResult、CurrentTargetResult、SnapshotResult、PriorRevisionResult、ReportCommand、TargetReportDTO、RouteResult、ServiceAckDTO、ProbeResult、ReportResult`。
- Repository evidence: 现controller/config使用textual协议数值和不可变DTO。
- Dependencies and consumers: 玉衡私有publisher、控制端与测试。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 声明私有 wire 的逐字段有界校验和稳定状态码，集合副本，UTC时间。
- Input/output and state mapping: 声明私有 wire 的逐字段有界校验和稳定状态码，集合副本，UTC时间。
- Required change: 声明私有 wire 的逐字段有界校验和稳定状态码，集合副本，UTC时间。
- Error and edge behavior: 禁止scalar coercion、额外字段、重复项、无正decimal或超限集合。
- Standards impact: MC-MODEL-001 MC-VALID-001 MC-JSON-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 玉衡私有publisher、控制端与测试具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 24 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProperties.java`

- Purpose: 保留旧caller及构造方式，加入与snapshot隔离的发布者映射和显式scope，沿现有issuer/资源/audience/租户/来源验证。
- Symbols: `Publisher scope与caller映射`。
- Repository evidence: 现同前缀只有callers和snapshot scope，验证已签TokenAuditProof。
- Dependencies and consumers: 专用授权链、受保护配置属性注入。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 保留旧caller及构造方式，加入与snapshot隔离的发布者映射和显式scope，沿现有issuer/资源/audience/租户/来源验证。
- Input/output and state mapping: 保留旧caller及构造方式，加入与snapshot隔离的发布者映射和显式scope，沿现有issuer/资源/audience/租户/来源验证。
- Required change: 保留旧caller及构造方式，加入与snapshot隔离的发布者映射和显式scope，沿现有issuer/资源/audience/租户/来源验证。
- Error and edge behavior: 配置默认空，无凭证不启用授权；两个控制动作的scope互不隐式授予。
- Standards impact: MC-VALID-001 MC-CONFIG-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 专用授权链、受保护配置属性注入具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 25 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressRoutePublicationConfiguration.java`

- Purpose: 固定命名注入短REPEATABLE_READ只读resolve和短写报告事务，使用现有transactionManager和primary。
- Symbols: `route READ/WRITE transactionTemplates`。
- Repository evidence: 现lease读事务只允许 read-only 3秒，metadata另有repeatable read。
- Dependencies and consumers: route authority。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 固定命名注入短REPEATABLE_READ只读resolve和短写报告事务，使用现有transactionManager和primary。
- Input/output and state mapping: 固定命名注入短REPEATABLE_READ只读resolve和短写报告事务，使用现有transactionManager和primary。
- Required change: 固定命名注入短REPEATABLE_READ只读resolve和短写报告事务，使用现有transactionManager和primary。
- Error and edge behavior: 启动不写快照，写入不包K8s或网络，DB失联有限超时。
- Standards impact: MC-BEAN-001 MC-ARCH-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: route authority具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 26 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressSecurityConfiguration.java`

- Purpose: 加入仅允许精确POST和对应scope的两个路径，复用已验证Bearer源、控制身份和权限拒绝审计。
- Symbols: `精确publisher安全链`。
- Repository evidence: 现已有snapshot路径独立SERVICE过滤器、严格审计和专用端口分离。
- Dependencies and consumers: route controller和OAuth授予目录。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 加入仅允许精确POST和对应scope的两个路径，复用已验证Bearer源、控制身份和权限拒绝审计。
- Input/output and state mapping: 加入仅允许精确POST和对应scope的两个路径，复用已验证Bearer源、控制身份和权限拒绝审计。
- Required change: 加入仅允许精确POST和对应scope的两个路径，复用已验证Bearer源、控制身份和权限拒绝审计。
- Error and edge behavior: 禁匿名、USER、snapshot token、非受信app或新公开端口；无通用internal匹配权。
- Standards impact: MC-VALID-001 MC-ARCH-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: route controller和OAuth授予目录具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 27 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressGateEvidenceValidator.java`

- Purpose: 根据已接受apps导出准确Route/Service/Probe集合，验证资源版本、观察代数、ACK实例全集及元组、特别是禁用探测。用Spring托管Jackson生成规范回执和摘要。
- Symbols: `route、service ACK和probe证明的必选集合策略`。
- Repository evidence: §2固定模板，原canonical codec、受控apps。
- Dependencies and consumers: route authority与报告回执。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 根据已接受apps导出准确Route/Service/Probe集合，验证资源版本、观察代数、ACK实例全集及元组、特别是禁用探测。用Spring托管Jackson生成规范回执和摘要。
- Input/output and state mapping: 根据已接受apps导出准确Route/Service/Probe集合，验证资源版本、观察代数、ACK实例全集及元组、特别是禁用探测。用Spring托管Jackson生成规范回执和摘要。
- Required change: 根据已接受apps导出准确Route/Service/Probe集合，验证资源版本、观察代数、ACK实例全集及元组、特别是禁用探测。用Spring托管Jackson生成规范回执和摘要。
- Error and edge behavior: 不采信孤立布尔值，禁止ACK空集、重复或额外对象，缺材料、旧探测、错误状态都不能成功。
- Standards impact: MC-PATTERN-001 MC-JSON-001 MC-VALID-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: route authority与报告回执具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 28 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressRoutePublicationService.java`

- Purpose: 短PRIMARY读取完整当前desired、直接锁配置/任务和永久意图；最终写ROUTE_GATE_<attempt>不可变逐项回执，成功变更全部启用快照及任务，同事务提交；成功后的OBSERVE证明较新漂移按同一attempt留不可变回执并置FAILED，续租状态不回退。历史续租、观察和退休各自有单向CAS。
- Symbols: `resolve和report两种入口、FINALIZE/OBSERVE/STOP_RENEWAL/RETIRE工作流`。
- Repository evidence: 已有 `DdcTenantIngressAcceptedMaterialReader` 与 Phase3 `READY`/`DISABLED_LOCAL`步骤。
- Dependencies and consumers: controller、现配置/任务查询、持久化、UI重试。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 短PRIMARY读取完整当前desired、直接锁配置/任务和永久意图；最终写ROUTE_GATE_<attempt>不可变逐项回执，成功变更全部启用快照及任务，同事务提交；成功后的OBSERVE证明较新漂移按同一attempt留不可变回执并置FAILED，续租状态不回退。历史续租、观察和退休各自有单向CAS。
- Input/output and state mapping: 短PRIMARY读取完整当前desired、直接锁配置/任务和永久意图；最终写ROUTE_GATE_<attempt>不可变逐项回执，成功变更全部启用快照及任务，同事务提交；成功后的OBSERVE证明较新漂移按同一attempt留不可变回执并置FAILED，续租状态不回退。历史续租、观察和退休各自有单向CAS。
- Required change: 短PRIMARY读取完整当前desired、直接锁配置/任务和永久意图；最终写ROUTE_GATE_<attempt>不可变逐项回执，成功变更全部启用快照及任务，同事务提交；成功后的OBSERVE证明较新漂移按同一attempt留不可变回执并置FAILED，续租状态不回退。历史续租、观察和退休各自有单向CAS。
- Error and edge behavior: 旧attempt/head/fence/digest、错应用、过期、重复、并行最终回执、K8s坏证据与没有真实身份时按fail-closed处理。
- Standards impact: MC-PATTERN-001 MC-TIME-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: controller、现配置/任务查询、持久化、UI重试具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 29 — `CREATE stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressRoutePublicationController.java`

- Purpose: 按Body完整读取、乐观限定体积；绝对路径不接query，现身份信息只用于凭证映射。使用明确权限资源/作用域和统一错误封装。
- Symbols: `两个固定POST映射与权限元数据`。
- Repository evidence: 原Lease Controller bounded Jackson、ValidationUtils和no-store。
- Dependencies and consumers: 玉衡固定HTTPS SERVICE endpoint。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 按Body完整读取、乐观限定体积；绝对路径不接query，现身份信息只用于凭证映射。使用明确权限资源/作用域和统一错误封装。
- Input/output and state mapping: 按Body完整读取、乐观限定体积；绝对路径不接query，现身份信息只用于凭证映射。使用明确权限资源/作用域和统一错误封装。
- Required change: 按Body完整读取、乐观限定体积；绝对路径不接query，现身份信息只用于凭证映射。使用明确权限资源/作用域和统一错误封装。
- Error and edge behavior: UI无新增HTTP变更；无可配置任意动作或可执行片段。
- Standards impact: MC-VALID-001 MC-BEAN-001 MC-JSON-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 玉衡固定HTTPS SERVICE endpoint具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 30 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningService.java`

- Purpose: 已有route gate失败或成功时退出旧owner回调，现成功owner步骤复用；正常Phase3失败/重试仍用原路径。
- Symbols: `withCurrent和projectProgress`。
- Repository evidence: 现P/F可处理owner事件且写PREPARED阶段。
- Dependencies and consumers: Phase3 Outbox worker。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 已有route gate失败或成功时退出旧owner回调，现成功owner步骤复用；正常Phase3失败/重试仍用原路径。
- Input/output and state mapping: 已有route gate失败或成功时退出旧owner回调，现成功owner步骤复用；正常Phase3失败/重试仍用原路径。
- Required change: 已有route gate失败或成功时退出旧owner回调，现成功owner步骤复用；正常Phase3失败/重试仍用原路径。
- Error and edge behavior: 并发旧回调不能覆写明确失败回执；成功终态不可退回。
- Standards impact: MC-PATTERN-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: Phase3 Outbox worker具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 31 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`

- Purpose: 重置本attempt终结计数，用既有单事务重试和提示。ROUTE_GATE_历史成功保存的业务失败回执继续不可变。
- Symbols: `retry当前任务与结果计数`。
- Repository evidence: 现UI只按同版本FAILED重试并增加attempt，重置真正FAILED步骤。
- Dependencies and consumers: 现 `/publish-tasks` UI与既有Outbox。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 重置本attempt终结计数，用既有单事务重试和提示。ROUTE_GATE_历史成功保存的业务失败回执继续不可变。
- Input/output and state mapping: 重置本attempt终结计数，用既有单事务重试和提示。ROUTE_GATE_历史成功保存的业务失败回执继续不可变。
- Required change: 重置本attempt终结计数，用既有单事务重试和提示。ROUTE_GATE_历史成功保存的业务失败回执继续不可变。
- Error and edge behavior: 不重复执行持久完成的owner步骤；R/fence不变。旧报告仍拒绝。
- Standards impact: MC-PATTERN-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 现 `/publish-tasks` UI与既有Outbox具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 32 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressTaskProjection.java`

- Purpose: 当前attempt读取ROUTE_GATE证据，逐项成功、撤销、失败理由和观察时间映射到现有字段，维持pending和history。
- Symbols: `当前attempt的逐项时间和状态`。
- Repository evidence: 现从Phase3步骤投影到原任务VO，`targets`不持久插入发布表。
- Dependencies and consumers: 原权限保护的管理UI。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 当前attempt读取ROUTE_GATE证据，逐项成功、撤销、失败理由和观察时间映射到现有字段，维持pending和history。
- Input/output and state mapping: 当前attempt读取ROUTE_GATE证据，逐项成功、撤销、失败理由和观察时间映射到现有字段，维持pending和history。
- Required change: 当前attempt读取ROUTE_GATE证据，逐项成功、撤销、失败理由和观察时间映射到现有字段，维持pending和history。
- Error and edge behavior: 非本attempt结果禁止影响当前UI，禁止伪造K8s Pod执行。
- Standards impact: MC-JSON-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 原权限保护的管理UI具备该项精确边界，后续仅按声明的路径和命令验证。

#### File 33 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressDesiredPO.java`

- Purpose: 持久状态读取承认数据库新增的终结成功。
- Symbols: `state`。
- Repository evidence: 原Jakarta Persisted约束只允许Phase 3三态。
- Dependencies and consumers: 受管DDL尾和Egon MP读回校验。
- Why now: 真实PRIMARY新事务写入SUCCESS后的读回暴露了约束缺口。
- Contract/signature changes: 持久模型识别SUCCESS，数据库守卫依然只允许PUBLISHING插入。
- Input/output and state mapping: `SUCCESS` 可用原Repository映射返回。
- Required change: 将持久状态枚举约束与新受管DDL对齐。
- Error and edge behavior: 其他未知状态继续拒绝。
- Standards impact: MC-MODEL-001 MC-VALID-001。
- Literal rule enforcement: Rule 2 持久读回继续受Bean Validation校验，Rule 6 状态按稳定字符串映射。
- Verification contribution: TEST-002实际事务读回SUCCESS。
- After this file: 当前路由权威能在同一事务读回已更新的成功状态。

#### File 34 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressConfigController.java`

- Purpose: 让玉衡网关实测收到实际配置快照的digest。
- Symbols: `config`。
- Repository evidence: 配置控制器已捕获pinned快照并写入实际R头。
- Dependencies and consumers: 共享Starter捕获的请求上下文，玉衡网关探测，原JS客户端。
- Why now: 原控制器缺少固定摘要回显，实际拨测需比较同一份完整材料。
- Contract/signature changes: 已授权的GET和HEAD成功响应增加 `X-Stellar-Entry-Digest`。
- Input/output and state mapping: 用已捕获快照的摘要和R，保持原公开JS字节、安全头及失败路径。
- Required change: 从 `pinned.digest()` 设置固定摘要头。
- Error and edge behavior: 无授权的请求不增加摘要头，HEAD只发头。
- Standards impact: MC-VALID-001 MC-JSON-001。
- Literal rule enforcement: Rule 2 复用原验证边界，Rule 11 保持原Controller职责。
- Verification contribution: TEST-004真实GET和HEAD验证严格R和实际快照摘要。
- After this file: 玉衡探测可以独立核对真实响应引用的材料。

#### File 35 — `CREATE docs/egon/plan/2026-12-02-11-25-tenant-ingress-phase4a-authority.md`

- Purpose: 记录测试命令、RED/GREEN输出、scope及首发/回退边界。
- Symbols: `本执行计划和实测回执`。
- Repository evidence: 上游为已批准4A内容和Phase3回执。
- Dependencies and consumers: 本提交与平台交付审查。
- Why now: 依赖前序测试、已有模型或上一步写成的窄持久接口。
- Contract/signature changes: 记录测试命令、RED/GREEN输出、scope及首发/回退边界。
- Input/output and state mapping: 记录测试命令、RED/GREEN输出、scope及首发/回退边界。
- Required change: 记录测试命令、RED/GREEN输出、scope及首发/回退边界。
- Error and edge behavior: 用严格v6结构锁文件；执行完成后补实际证据及本地提交范围。
- Standards impact: MC-SCOPE-001 MC-TEST-001，MC-SCOPE-001。
- Literal rule enforcement: Rule 11 保持既有层级和owned scope；Rule 2/Rule 6 依本文件的授权、固定数据/校验边界保持；Rule 10 使用明确UTC及既有兼容边界。
- Verification contribution: TEST-001结构；TEST-002实际事务；TEST-003退役和隔离；TEST-004 HTTP拒绝和逐项证据，按角色适用。
- After this file: 本提交与平台交付审查具备该项精确边界，后续仅按声明的路径和命令验证。

- Validation working directory: `tianshu-service` 的一次性基线与候选归档。
- Verification command: `mvn -B -o -Dmaven.repo.local=/private/tmp/stellar-tenant-phase4a/maven-phase4a -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -DreuseForks=false -Dtest=DdcTenantIngressWorkflowPersistenceIT,DdcTenantIngressRoutePublicationTest,DdcTenantIngressHttpTest,DdcTenantIngressLeaseServiceTest,DdcTenantIngressManagementPersistenceTest,DdcTenantIngressPersistenceTest,DdcTianshuDdlContractTest,DdcI18nTopologyUpgradeTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- Expected result: 所选功能和启用的真实PostgreSQL项目通过。核对精确测试选择、实际成功与未执行项，不能以跳过当通过。
- Failure returns to: 保持Step未验证，回到对应锁定断言及精确路径，持久未知提交用新事务/可读回执确认。
- Completion criteria: 各功能目标及窄Scope真实证据、无历史SQL变化、回执与代码提交一致、已保护工作保持。
- Rollback: 提交前回退本Step候选，数据库用一次性fixture。4B备份恢复须回到相同完整Primary和配套旧制品，保留受管历史、材料和回执。
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcTianshuDdlContractTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementPersistenceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressPersistenceTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/migration/DdcI18nTopologyUpgradeTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressHttpTest.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressRoutePublicationTest.java`, `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/V20261202_003__tianshu_tenant_ingress_route_publication.sql`, `stellar-enclosure-tianshu-admin/src/main/resources/db/egon-mp/repository-manifest.json`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcDatabaseReadyValidator.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/migration/DdcPersistenceMigrationCli.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressSnapshotPO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/bo/DdcTenantIngressLeaseRowBO.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressSnapshotMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressSnapshotRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressSnapshotRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseService.java`, `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/service/config/DdcTenantIngressLeaseServiceTest.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/dao/DdcTenantIngressManagementMapper.java`, `stellar-enclosure-tianshu-admin/src/main/resources/mybatis/mapper/tianshu/DdcTenantIngressManagementMapper.xml`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/DdcTenantIngressManagementRepository.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/repository/impl/DdcTenantIngressManagementRepositoryImpl.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/dto/DdcTenantIngressRoutePublicationDTO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressProperties.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/config/DdcTenantIngressRoutePublicationConfiguration.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/security/config/DdcTenantIngressSecurityConfiguration.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressGateEvidenceValidator.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressRoutePublicationService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressRoutePublicationController.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressProvisioningService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressPublicationService.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/service/ingress/DdcTenantIngressTaskProjection.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/po/DdcTenantIngressDesiredPO.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/controller/config/DdcTenantIngressConfigController.java`, `docs/egon/plan/2026-12-02-11-25-tenant-ingress-phase4a-authority.md`.
- Commit: `feat(tianshu): verify tenant ingress publication and retire drained snapshots`。

### Step 2 — 未观测旧 Route 的排空证据

- Requirements: PLAN-REQ-002, PLAN-REQ-004
- Dependencies: Step 1 和玉衡报告中的真实 Route 资源身份。
- Baseline state: 精确提交 `7bc5889537e79f9c3d4bacd7a4aeb77667c44539`，已执行85项验证。玉衡读取已归属但未收到条件的 Route 时会得到 null observedGeneration。
- Observable outcome: 已撤销绑定可基于尚无状态的旧 Route 开始排空。相同的未观测状态不能作为 FINALIZE 的通过证据。
- End state: 历史报告和正式发布各按现有证据规则执行，排空、永久围栏、旧引用及事务守卫继续生效。
- Test-first gate: Required。对基线运行新增真实 PRIMARY 断言，从业务拒绝取得 RED，再执行 DTO 纠正并回查 GREEN。
- Manual Checks: MC-REUSE-001, MC-VALID-001, MC-JSON-001, MC-SCOPE-001, MC-TEST-001
- Literal Rules: Rule 2, Rule 6, Rule 11
- Ordered files:

#### File 1 — `MODIFY stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`

- Purpose: 将真实隔离 PostgreSQL 流程的旧 Route 证据扩为有状态与无状态混合的完整六槽。
- Symbols: `disabledSnapshotCannotRetireBeforeANewCommittedDrainObservationAndDoesNotConsumeLiveCapacity`。
- Repository evidence: 已有的真实 PRIMARY 停续租和 18 秒排空夹具。
- Dependencies and consumers: 现有玉衡实际 Route 清单、天枢历史指令和正式发布门禁。
- Why now: 阶段联调发现旧 Route 的未观测状态阻断已授权的排空流程。
- Contract/signature changes: 正式发布的观测条件和固定报告字段继续生效。
- Input/output and state mapping: 同一实验验证当前发布的 PASSED 证据仍需匹配 observedGeneration。
- Required change: 先让现有 DTO 拒绝未观测的已归属 Route，取得业务错误 RED。
- Error and edge behavior: 六槽清单、永久资源归属、旧引用、真实18秒下界和正式通过证据均按原门槛验证。
- Standards impact: MC-VALID-001 MC-SCOPE-001 MC-TEST-001。
- Literal rule enforcement: Rule 2 保留原业务校验，Rule 6 保留固定协议字段，Rule 11 沿用现有服务边界。
- Verification contribution: TEST-005。
- After this file: 同一实验验证当前发布的 PASSED 证据仍需匹配 observedGeneration。

#### File 2 — `MODIFY stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/dto/DdcTenantIngressRoutePublicationDTO.java`

- Purpose: 历史工作流按 Kubernetes 资源身份核对是否仍存在先前的 Route。
- Symbols: `RouteEvidenceDTO.hasCompleteIdentity`。
- Repository evidence: 玉衡可看到已经 CREATE 的未挂父 Route；正式成功检测在 requireReadyRoutes 比对 generation。
- Dependencies and consumers: 现有玉衡实际 Route 清单、天枢历史指令和正式发布门禁。
- Why now: 阶段联调发现旧 Route 的未观测状态阻断已授权的排空流程。
- Contract/signature changes: 正式发布的观测条件和固定报告字段继续生效。
- Input/output and state mapping: 历史阶段可推进，正式成功阶段仍拒绝 null 或不匹配的 observedGeneration。
- Required change: 身份字段要求 UID、R、fence、digest、resourceVersion 和 generation，允许未观测的历史 Route。
- Error and edge behavior: 六槽清单、永久资源归属、旧引用、真实18秒下界和正式通过证据均按原门槛验证。
- Standards impact: MC-VALID-001 MC-SCOPE-001 MC-TEST-001。
- Literal rule enforcement: Rule 2 保留原业务校验，Rule 6 保留固定协议字段，Rule 11 沿用现有服务边界。
- Verification contribution: TEST-005。
- After this file: 历史阶段可推进，正式成功阶段仍拒绝 null 或不匹配的 observedGeneration。

#### File 3 — `MODIFY docs/egon/plan/2026-12-02-11-25-tenant-ingress-phase4a-authority.md`

- Purpose: 记录当前最小纠正和保留的条件。
- Symbols: `Step 2`。
- Repository evidence: 本计划已经授权隔离停续租与退役。
- Dependencies and consumers: 现有玉衡实际 Route 清单、天枢历史指令和正式发布门禁。
- Why now: 阶段联调发现旧 Route 的未观测状态阻断已授权的排空流程。
- Contract/signature changes: 正式发布的观测条件和固定报告字段继续生效。
- Input/output and state mapping: 后续资料能用单独提交区分初始候选和纠正候选。
- Required change: 保留原Step，增加纠正的输入、证据与提交范围。
- Error and edge behavior: 六槽清单、永久资源归属、旧引用、真实18秒下界和正式通过证据均按原门槛验证。
- Standards impact: MC-VALID-001 MC-SCOPE-001 MC-TEST-001。
- Literal rule enforcement: Rule 2 保留原业务校验，Rule 6 保留固定协议字段，Rule 11 沿用现有服务边界。
- Verification contribution: TEST-005。
- After this file: 后续资料能用单独提交区分初始候选和纠正候选。

- Validation working directory: 一次性天枢候选归档和仅监听loopback的PostgreSQL 18.3。
- Verification command: `mvn -B -o -Dmaven.repo.local=/private/tmp/stellar-tenant-phase4a/maven-phase4a -Daether.enhancedLocalRepository.trackingFilename=.codex-ingress-offline -pl stellar-enclosure-tianshu-admin -am -Dtest=DdcTenantIngressWorkflowPersistenceIT#disabledSnapshotCannotRetireBeforeANewCommittedDrainObservationAndDoesNotConsumeLiveCapacity,DdcTenantIngressRoutePublicationTest -Dsurefire.failIfNoSpecifiedTests=false test`，并运行Step 1的迁移与回归集合。
- Expected result: RED显示历史观察被 `TENANT_INGRESS_ROUTE_EVIDENCE_INVALID` 错误阻断，GREEN在相同证明上成功停续租与观察，在未观测的正式发布证明上拒绝。
- Failure returns to: 回查租约事务前置和实际报告映射，保留现有运行范围。
- Completion criteria: PG实测正反路径、旧引用及18秒检查通过，Plan严格校验，局部提交。
- Rollback: 单独回退Step 2代码并配回首个本地候选。所有迁移与约束沿用Step 1。
- Commit paths: `stellar-enclosure-tianshu-admin/src/test/java/top/egon/cola/component/tianshu/admin/persistence/DdcTenantIngressWorkflowPersistenceIT.java`, `stellar-enclosure-tianshu-admin/src/main/java/top/egon/cola/component/tianshu/admin/model/dto/DdcTenantIngressRoutePublicationDTO.java`, `docs/egon/plan/2026-12-02-11-25-tenant-ingress-phase4a-authority.md`.
- Commit: `fix(tianshu): allow unobserved routes in drain history`。

## 8. Test, Validation, and Quality Gates

| Test | Required proof |
| --- | --- |
| TEST-001 | strict v6、DDL尾断言RED/GREEN、旧14脚本字节与manifest不变、同原拓扑。 |
| TEST-002 | 真实隔离PRIMARY覆盖resolve、全部通过原子成功、双目标事务故障、成功后漂移、失败重试/旧attempt/重复report。 |
| TEST-003 | 真实隔离PRIMARY覆盖REVOKED可见后观察，再跨真实排空阈值、受管退休、释放容量和known重连。 |
| TEST-004 | 固定SERVICE HTTP、错误租户/scopes/端口/格式，证据集合缺失及精确Route/ACK/probe门禁。 |
| TEST-005 | 已归属无状态或混合状态旧 Route 可开始真实排空，同一缺状态对 PASSED FINALIZE 无效。 |

实际验证使用一次性 loopback PostgreSQL 18.3 PRIMARY 和隔离 Starter。八个所选测试类共 85 个通过、0 失败、0 错误、0 跳过。

- TEST-001 基线 RED 期望15条而实有14条。候选验证第15条、旧14条SQL字节、旧 manifest 前缀和原拓扑，空库及14→15重跑通过。003 SHA-256 为 `89ba7a4b183c7fd3d1c8230a73db1a3f2866eaae9a27be8a8d9fd67803a45188`。
- TEST-002 真实两租户同时置SERVING，第二个快照约束失败时第一个快照和全部回执回滚，精确重放保留原回执，同ID异内容、缺少目标及旧attempt拒绝，当前R重试复用原身份与持久步骤。
- TEST-003 先观察已提交REVOKED再以PRIMARY实测18秒。未排空或仍被Route引用的历史拒绝退休，退休后实际保留容量减少，旧known仍获取REVOKED且没有材料。正常兼容升级已停止历史续租时仍如实记录当前版本漂移。
- TEST-004 通过固定Service令牌与路径的实际入站过滤链，验证读写scope、错误租户、错误端口、脏JSON、无效固定码和ordinal拒绝。GET、HEAD 的digest头以原路径缺失形成RED，候选检验原JavaScript字节、R、digest和HEAD空体。
- TEST-005 基线 RED 从隔离 PostgreSQL 18.3 PRIMARY 的 `STOP_RENEWAL` 返回 `TENANT_INGRESS_ROUTE_EVIDENCE_INVALID`。同一夹具在候选的无状态和混合状态均可提交，当前正式发布缺少 observedGeneration 时拒绝并保留 PREPARED 与 PUBLISHING。真实 18 秒、仍引用旧R和最终退休路径一起通过，候选全量 85 项通过，0 失败、0 错误、0 跳过。
- 隔离 Starter SHA-256 为 `bccccdec3e7ec0947e6f520296338bcd68ca036d2b182afd6de5e3beed884f5c`。真实部署、Gateway和生产容量为4B。

## 9. Migration, Compatibility, Rollout, and Rollback

`20261202_003`仅追加到已纳入管理的原拓扑。既有14版及其历史不可改写。4B可用已锁定的Phase3制品或4A制品的明确14条历史前缀按原命令完成002拓扑历史升级，再用4A制品的同拓扑受管初始化追加003，随后以同制品执行validate。空库同一4A制品初始化并校验。时间列可空且没有default，追加无需重写所有行。ALTER TABLE取得ACCESS EXCLUSIVE，CHECK校验与部分索引建立扫描表。正式窗口需复核锁等待、事务时长、表与索引体积、WAL生成速率、复制延迟和备份恢复。隔离验证涵盖空库与受管增量路径。原DDL失败/未知提交保留现场，停止后续写并通过新连接验证是否提交，用相同受管尾重跑。冷启动回退使用匹配的备份与历史，不手改数据库指纹或强删快照。

## 10. Requirement-to-Step Traceability Matrix

| Requirement | Step | Gate |
| --- | --- | --- |
| PLAN-REQ-001 | 1 | TEST-002 TEST-004 |
| PLAN-REQ-002 | 1, 2 | TEST-002 TEST-004 TEST-005 |
| PLAN-REQ-003 | 1 | TEST-002 |
| PLAN-REQ-004 | 1, 2 | TEST-003 TEST-005 |
| PLAN-REQ-005 | 1 | TEST-001 TEST-002 TEST-003 TEST-004 |

## 11. Risks, Blockers, and User Decisions

真实服务caller资源、凭据、网关与S3/DB维护窗口属于4B。报告的实际K8s源由玉衡确定，天枢严格验证同一授权调用方、权威当前版本、时效和必选证据全集。正式运行需要以实际历史和100租户最大包络检查PRIMARY查询计划、索引写放大、报告事务锁等待和客户端时效预算。Phase3 owner编排必须先为每目标形成READY或DISABLED_LOCAL；已有公开模板与普通发布能力按原契约保留。

## 12. Review and Acceptance

### 12.5 Blocking Manual Check

| Check ID | Applicability | Status | Evidence | Finding | Required action/exception |
| --- | --- | --- | --- | --- | --- |
| MC-ARCH-001 | Applicable | PASS | 已有传统Controller/Service/Repository/Mapper与MP逻辑路由，§5无新层 | 计划已经定位现有边界和验证入口 | 核对模块和方向 |
| MC-REUSE-001 | Applicable | PASS | DdcTenantIngressSnapshotRepository与DdcTenantContextExecutor、原Step与Outbox已锁定 | 计划已经定位现有边界和验证入口 | 验证复用接线 |
| MC-DEP-001 | Applicable | PASS | 模块已具备Jackson/Jakarta/Spring/Egon，§5无POM | 计划已经定位现有边界和验证入口 | 查看最终依赖diff |
| MC-NAME-001 | Applicable | PASS | PO、DTO、Command、Result与现有角色类型逐一可追踪 | 计划已经定位现有边界和验证入口 | 编译后核对语义后缀 |
| MC-VALID-001 | Applicable | PASS | 固定SERVICE过滤链、边界Parser和Jakarta validation有正负用例 | 计划已经定位现有边界和验证入口 | 检查拥有单一输入入口 |
| MC-MODEL-001 | Applicable | PASS | 既有SnapshotPO保留Lombok/MP，私有record不可变且UTC字段独立 | 计划已经定位现有边界和验证入口 | 核对MP映射与PG |
| MC-CONVERT-001 | Applicable | PASS | Mapper固定现有直接构造/现有MapStruct，无新Converter | 计划已经定位现有边界和验证入口 | 确认插件生成与边界映射 |
| MC-LOG-001 | Applicable | PASS | 固定失败原因及证据摘要，隔离稳定日志 | 计划已经定位现有边界和验证入口 | 不输出Report原材料或Token |
| MC-BEAN-001 | Applicable | PASS | 固定Bean名与审计过滤器，明确依赖构造和Qualifier | 计划已经定位现有边界和验证入口 | 验证Spring上下文 |
| MC-UTIL-001 | Applicable | PASS | JDK与现有组件；待注入端点只用现有协议类 | 计划已经定位现有边界和验证入口 | 查看imports和依赖 |
| MC-JSON-001 | Applicable | PASS | 显式字符串ID/R/fence、Report限量，原事件保持 | 计划已经定位现有边界和验证入口 | 核验精确字段、拒绝未知字段 |
| MC-TIME-001 | Applicable | PASS | TIME-001/002给出UTC/PRIMARY/时效/排空与真实夹具 | 计划已经定位现有边界和验证入口 | 验18秒和正负时效 |
| MC-CONFIG-001 | Applicable | PASS | publisher callers与既有同前缀默认空，无运行部署配方修改 | 计划已经定位现有边界和验证入口 | 核验单一绑定且旧caller兼容 |
| MC-PATTERN-001 | Applicable | PASS | 各工作流命令负责单向转换，同PRIMARY聚合并验证证据 | 计划已经定位现有边界和验证入口 | 核验分阶段先后和幂等 |
| MC-SCOPE-001 | Applicable | PASS | §5显式路径、baseline和Phase4A隔离约束，无运维动作 | 计划已经定位现有边界和验证入口 | 校验diff与保留证明 |
| MC-TEST-001 | Applicable | PASS | 第15尾RED后真实PG和真实HTTP入站fixture有客观门槛 | 计划已经定位现有边界和验证入口 | 执行与回查日志 |
| MC-BLOCKER-001 | Applicable | PASS | 本地实现有可执行路径；确认最终私有wire在同受控scope | 计划已经定位现有边界和验证入口 | 交付前关闭所有适用检查 |

### 12.6 Final verdict

PASS — Ready for user review
