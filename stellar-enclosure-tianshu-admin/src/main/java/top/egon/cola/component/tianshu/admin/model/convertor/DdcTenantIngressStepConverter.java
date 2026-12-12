package top.egon.cola.component.tianshu.admin.model.convertor;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import top.egon.cola.component.common.core.converter.BaseForwardConverter;
import top.egon.cola.component.tianshu.admin.model.bo.DdcTenantIngressStepBO;
import top.egon.cola.component.tianshu.admin.model.po.DdcTenantIngressStepPO;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface DdcTenantIngressStepConverter
        extends BaseForwardConverter<DdcTenantIngressStepPO, DdcTenantIngressStepBO> {
}
