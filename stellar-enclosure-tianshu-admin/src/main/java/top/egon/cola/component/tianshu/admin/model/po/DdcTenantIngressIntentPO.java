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
@TableName("ddc_tenant_ingress_intent")
public class DdcTenantIngressIntentPO extends EgonModel<DdcTenantIngressIntentPO> {
    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]{0,31}$", groups = {Insert.class, Persisted.class})
    private String environment;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(min = 3, max = 32, groups = {Insert.class, Persisted.class})
    private String code;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(max = 64, groups = {Insert.class, Persisted.class})
    private String host;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(max = 69, groups = {Insert.class, Persisted.class})
    private String authHost;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "create|adopt", groups = {Insert.class, Persisted.class})
    private String mode;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @Positive(groups = {Insert.class, Persisted.class})
    private Long requestedAdoptId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @Size(min = 1, max = 128, groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "[A-Za-z0-9._:@-]+", groups = {Insert.class, Persisted.class})
    private String initialAdminSubject;

    @Positive(groups = {Insert.class, Persisted.class})
    private Long identityTenantId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Size(min = 1, max = 64, groups = {Insert.class, Persisted.class})
    private String originChangeId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Positive(groups = {Insert.class, Persisted.class})
    private Long originRevision;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    @Pattern(regexp = "[0-9a-f]{64}", groups = {Insert.class, Persisted.class})
    private String originDigest;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    @NotNull(groups = {Insert.class, Persisted.class})
    private String originDefinition;

    @NotNull(groups = {Insert.class, Persisted.class})
    @Positive(groups = {Insert.class, Persisted.class})
    private Long fence;

    @NotNull(groups = {Insert.class, Persisted.class})
    private Boolean revoked;
}
