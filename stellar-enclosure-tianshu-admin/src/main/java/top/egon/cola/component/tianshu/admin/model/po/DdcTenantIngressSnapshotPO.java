package top.egon.cola.component.tianshu.admin.model.po;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;
import top.egon.cola.component.common.mybatis.model.EgonModel;
import top.egon.cola.component.common.mybatis.model.EgonColaModelValidationGroups.Insert;
import top.egon.cola.component.common.mybatis.model.EgonColaModelValidationGroups.Persisted;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@TableName("ddc_tenant_ingress_snapshot")
public class DdcTenantIngressSnapshotPO extends EgonModel<DdcTenantIngressSnapshotPO> {
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Positive(groups = {Insert.class, Persisted.class})
    private Long bindingId;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Positive(groups = {Insert.class, Persisted.class})
    private Long revision;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Positive(groups = {Insert.class, Persisted.class})
    private Long fence;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "[0-9a-f]{64}", groups = {Insert.class, Persisted.class})
    private String digest;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    private String material;
    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "PREPARED|SERVING|REVOKED", groups = {Insert.class, Persisted.class})
    private String state;
    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private Instant drainObservedAt;
    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private Instant retiredAt;
}
