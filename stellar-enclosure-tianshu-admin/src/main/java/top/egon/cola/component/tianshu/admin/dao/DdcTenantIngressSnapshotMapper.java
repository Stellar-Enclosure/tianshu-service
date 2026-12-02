package top.egon.cola.component.tianshu.admin.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressLeaseRowBO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressSnapshotPO;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;

@Mapper
public interface DdcTenantIngressSnapshotMapper extends EgonColaMapper<DdcTenantIngressSnapshotPO> {
    @Override
    default DdcTenantIngressSnapshotPO selectActiveById(Serializable id) {
        throw new UnsupportedOperationException("TENANT_INGRESS_AUTHORITY_BATCH_REQUIRED");
    }

    @Override
    default List<DdcTenantIngressSnapshotPO> selectActiveByIds(Collection<? extends Serializable> ids) {
        throw new UnsupportedOperationException("TENANT_INGRESS_AUTHORITY_BATCH_REQUIRED");
    }

    @Override
    default int deleteVersionedById(DdcTenantIngressSnapshotPO entity) {
        throw new UnsupportedOperationException("TENANT_INGRESS_AUTHORITY_READ_ONLY");
    }

    List<DdcTenantIngressLeaseRowBO> selectAuthorityBatch(
            @Param("ownerTenantId") long ownerTenantId,
            @Param("environment") String environment,
            @Param("allowedApps") String allowedApps,
            @Param("knownRevisions") String knownRevisions,
            @Param("maxRows") int maxRows);
}
