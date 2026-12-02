package top.egon.cola.component.tianshu.admin.repository.impl;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.component.common.mybatis.extension.EgonColaRepository;
import top.egon.cola.component.tianshu.admin.dao.DdcTenantIngressSnapshotMapper;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO.KnownRevisionBO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressSnapshotPO;
import top.egon.cola.component.tianshu.admin.repository.DdcTenantIngressSnapshotRepository;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

@Slf4j
@Repository("ddcTenantIngressSnapshotRepository")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DdcTenantIngressSnapshotRepositoryImpl
        extends EgonColaRepository<DdcTenantIngressSnapshotMapper, DdcTenantIngressSnapshotPO>
        implements DdcTenantIngressSnapshotRepository {
    @Qualifier("ddcTenantIngressSnapshotMapper") private final DdcTenantIngressSnapshotMapper mapper;
    @Qualifier("egon.cola.component.mybatis-plus-top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties")
    private final EgonColaMybatisPlusProperties properties;
    @Qualifier("dataSource") private final DataSource dataSource;

    @Override
    public List<DdcTenantIngressLeaseRowBO> readPrimaryBatch(String environment, Set<String> allowedApps,
                                                             List<KnownRevisionBO> known, int maxRows) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isCurrentTransactionReadOnly() || !isPhysicalPrimary()) {
            throw new IllegalStateException("TIANSHU_TENANT_INGRESS_PRIMARY_TRANSACTION_REQUIRED");
        }
        // One bound JSON object keeps the SQL shape constant for every supported batch size.
        var revisions = JsonNodeFactory.instance.objectNode();
        for (KnownRevisionBO revision : known) {
            revisions.put(revision.host() + "/" + revision.revision(), true);
        }
        return mapper.selectAuthorityBatch(EgonColaTenantIdProvider.currentTenantId(), environment,
                String.join(",", allowedApps), revisions.toString(), maxRows);
    }

    private boolean isPhysicalPrimary() {
        // This fixed technical query probes the role on the same transaction-bound datasource.
        // All tenant authority rows go through the guarded Mapper query.
        var connection = DataSourceUtils.getConnection(dataSource);
        try (var statement = connection.createStatement()) {
            DataSourceUtils.applyTransactionTimeout(statement, dataSource);
            try (var rows = statement.executeQuery("SELECT NOT pg_is_in_recovery()")) {
                return rows.next() && rows.getBoolean(1);
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("TIANSHU_TENANT_INGRESS_PRIMARY_UNAVAILABLE", failure);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    @Override
    public DdcTenantIngressSnapshotMapper getBaseMapper() {
        return mapper;
    }

    @Override
    protected EgonColaMybatisPlusProperties getProperties() {
        return properties;
    }
}
