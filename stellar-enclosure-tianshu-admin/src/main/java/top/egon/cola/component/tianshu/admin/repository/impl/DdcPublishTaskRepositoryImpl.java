package top.egon.cola.component.tianshu.admin.repository.impl;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.core.pojo.PageQuery;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.component.common.mybatis.extension.EgonColaRepository;
import top.egon.cola.component.common.mybatis.model.EgonColaIdentifierGenerator;
import top.egon.cola.component.tianshu.admin.common.DdcAdminException;
import top.egon.cola.component.tianshu.admin.dao.DdcPublishTaskMapper;
import top.egon.cola.component.tianshu.admin.model.bo.DdcPublishTaskBO;
import top.egon.cola.component.tianshu.admin.model.convertor.DdcPublishTaskConverter;
import top.egon.cola.component.tianshu.admin.model.po.DdcPublishTaskPO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcPageResult;
import top.egon.cola.component.tianshu.admin.model.vo.DdcTenantIngressScopeVO;
import top.egon.cola.component.tianshu.admin.repository.DdcPublishTaskRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Slf4j
@Repository("ddcPublishTaskRepository")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@Validated
public class DdcPublishTaskRepositoryImpl extends EgonColaRepository<DdcPublishTaskMapper, DdcPublishTaskPO>
        implements DdcPublishTaskRepository {

    @Qualifier("ddcPublishTaskMapper") private final DdcPublishTaskMapper mapper;
    @Qualifier("ddcPublishTaskConverterImpl") private final DdcPublishTaskConverter converter;
    @Qualifier("egon.cola.component.mybatis-plus-top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties")
    private final EgonColaMybatisPlusProperties properties;
    @Qualifier("egonColaIdentifierGenerator") private final EgonColaIdentifierGenerator identifierGenerator;

    @Override public DdcPublishTaskMapper getBaseMapper() { return mapper; }
    @Override protected EgonColaMybatisPlusProperties getProperties() { return properties; }

    private Long tenantId() { return EgonColaTenantIdProvider.currentTenantId(); }
    private String actor() {
        String actor = MDC.get("userId");
        if (actor == null || actor.isBlank()) throw new IllegalStateException("TIANSHU_AUDIT_ACTOR_REQUIRED");
        return actor;
    }

    @Override public Optional<DdcPublishTaskBO> findByChangeId(String changeId) {
        return Optional.ofNullable(mapper.selectByChangeId(tenantId(), changeId)).map(converter::toTarget);
    }
    @Override public Optional<DdcPublishTaskBO> findForUpdateByChangeId(String changeId) {
        return Optional.ofNullable(mapper.selectForUpdateByChangeId(tenantId(), changeId)).map(converter::toTarget);
    }

    @Override
    public int updateNativeEvidence(DdcPublishTaskBO task, JsonNode evidence, String nativeStatus,
            String failureStage, LocalDateTime changedAt) {
        return mapper.updateNativeEvidence(tenantId(), task, evidence, nativeStatus, failureStage, changedAt,
                actor(), auditTime());
    }

    @Override
    public int resetNativeForRetry(DdcPublishTaskBO task, String operator, LocalDateTime changedAt) {
        return mapper.resetNativeForRetry(tenantId(), task, operator, changedAt, actor(), auditTime());
    }
    @Override public List<DdcPublishTaskBO> findAll() {
        return findAllVisible(null);
    }

    @Override public List<DdcPublishTaskBO> findAllVisible(DdcTenantIngressScopeVO excludedScope) {
        return converter.toTargetList(mapper.selectAll(tenantId(), excludedScope));
    }
    @Override public DdcPageResult<DdcPublishTaskBO> search(String bizCode, String env, String appCode,
            String status, String changeId, PageQuery pageQuery) {
        return searchVisible(bizCode, env, appCode, status, changeId, pageQuery, null);
    }

    @Override public DdcPageResult<DdcPublishTaskBO> searchVisible(String bizCode, String env, String appCode,
            String status, String changeId, PageQuery pageQuery,
            DdcTenantIngressScopeVO excludedScope) {
        PageQuery page = pageQuery == null ? PageQuery.defaultPage() : pageQuery;
        Long tenant = tenantId();
        List<DdcPublishTaskBO> records = converter.toTargetList(mapper.selectSearch(tenant, bizCode, env,
                appCode, status, changeId, page.offset(), page.pageSize(), excludedScope));
        return DdcPageResult.<DdcPublishTaskBO>builder().records(records)
                .total(mapper.countSearch(tenant, bizCode, env, appCode, status, changeId, excludedScope))
                .pageNo(page.pageNo()).pageSize(page.pageSize()).build();
    }

    @Override public DdcPublishTaskBO insert(DdcPublishTaskBO command) {
        DdcPublishTaskPO row = converter.toSource(command);
        long id = identifierGenerator.nextId(row);
        row.setId(id).setTenantId(tenantId());
        if (row.getPublicId() == null || row.getPublicId().isBlank()) row.setPublicId(Long.toString(id));
        try {
            if (!save(row)) throw new IllegalStateException("TIANSHU_PUBLISH_TASK_INSERT_NOT_APPLIED");
        } catch (DataIntegrityViolationException failure) {
            if (businessKeyConflict(failure)) throw new DdcAdminException("publish change id already exists", failure);
            throw failure;
        }
        return converter.toTarget(row);
    }

    private boolean businessKeyConflict(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            String message = cause.getMessage();
            if (message != null && (message.contains("uk_publish_task_business")
                    || message.contains("uk_publish_task_public"))) return true;
        }
        return false;
    }

    private java.time.Instant auditTime() {
        return java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    @Override public Optional<DdcPublishTaskBO> findFirstByBizCodeAndEnvAndAppCodeAndResourceNameAndStatusIn(
            String bizCode, String env, String appCode, String resourceName, Collection<String> statuses) {
        return statuses == null || statuses.isEmpty() ? Optional.empty()
                : Optional.ofNullable(mapper.selectFirstByScopeAndResourceAndStatusIn(
                        tenantId(), bizCode, env, appCode, resourceName, statuses)).map(converter::toTarget);
    }
}
