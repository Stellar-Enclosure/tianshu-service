package top.egon.cola.component.tianshu.admin.model.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;
import top.egon.cola.component.common.mybatis.model.EgonModel;
import top.egon.cola.component.common.mybatis.model.EgonColaModelValidationGroups.Insert;
import top.egon.cola.component.common.mybatis.model.EgonColaModelValidationGroups.Persisted;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@TableName("ddc_tenant_ingress_binding")
public class DdcTenantIngressManagementBindingPO extends EgonModel<DdcTenantIngressManagementBindingPO> {
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]{0,31}$", groups = {Insert.class, Persisted.class})
    private String environment;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(max = 64, groups = {Insert.class, Persisted.class})
    private String host;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Positive(groups = {Insert.class, Persisted.class})
    private Long identityTenantId;

    @NotNull(groups = {Insert.class, Persisted.class})
    @Positive(groups = {Insert.class, Persisted.class})
    private Long fence;

    @NotNull(groups = {Insert.class, Persisted.class})
    private Boolean revoked;
}
