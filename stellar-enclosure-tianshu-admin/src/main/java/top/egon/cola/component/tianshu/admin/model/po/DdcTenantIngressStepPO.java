package top.egon.cola.component.tianshu.admin.model.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
@TableName("ddc_tenant_ingress_step")
public class DdcTenantIngressStepPO extends EgonModel<DdcTenantIngressStepPO> {
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(min = 1, max = 64, groups = {Insert.class, Persisted.class})
    private String changeId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(min = 3, max = 32, groups = {Insert.class, Persisted.class})
    private String code;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(min = 1, max = 64, groups = {Insert.class, Persisted.class})
    private String step;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "[0-9a-f]{64}", groups = {Insert.class, Persisted.class})
    private String requestDigest;

    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "PENDING|SUCCEEDED|FAILED", groups = {Insert.class, Persisted.class})
    private String state;

    private String result;

    @Size(min = 1, max = 128, groups = {Insert.class, Persisted.class})
    private String errorCode;
}
