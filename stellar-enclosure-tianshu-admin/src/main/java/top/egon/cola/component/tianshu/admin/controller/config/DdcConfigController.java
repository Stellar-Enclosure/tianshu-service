package top.egon.cola.component.tianshu.admin.controller.config;

import top.egon.cola.component.tianshu.admin.permission.DdcPermissionCodes;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.RequiresPermissions;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.common.core.pojo.PageQuery;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.component.common.core.pojo.ResultRecord;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigCreateRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigQueryRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigPreviewQuery;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigPreviewVO;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigRollbackRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcConfigUpdateRequest;
import top.egon.cola.component.tianshu.admin.model.dto.DdcPublishRequest;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigVO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcConfigVersionVO;
import top.egon.cola.component.tianshu.admin.model.vo.DdcPublishResultVO;
import top.egon.cola.component.tianshu.admin.service.config.DdcConfigService;
import top.egon.cola.component.tianshu.admin.service.publish.DdcPublishService;
import top.egon.cola.component.tianshu.admin.support.DdcAdminPageSupport;
import top.egon.cola.component.yuheng.openapi.annotation.EgonApiCatalog;
import top.egon.cola.component.yuheng.openapi.annotation.EgonGatewayPolicy;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScope;

import java.util.List;

@Slf4j
@RestController("ddcConfigController")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@RequestMapping("/api/v1/tianshu/configs")
@Tag(name = "tianshu-admin-tianshu-config-controller", description = "DdcConfigController 管理接口组")
@EgonApiCatalog(
        businessDomainCode = "xingyuan",
        businessDomainName = "平台治理域",
        entityDomainCode = "tianshu-admin",
        entityDomainName = "Dynamic Config Center 管理实体域",
        interfaceGroupCode = "tianshu"
)
@TianquanDataScope(menu = "tianxuan.page.config.items", fallbackMenus = {"tianshu.page.configs"})
public class DdcConfigController {

    @Qualifier("ddcConfigService") private final DdcConfigService configService;
    @Qualifier("ddcPublishService") private final DdcPublishService publishService;

    @Operation(operationId = "tianshu.ddcConfigController.list")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.list", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.list")
    @RequiresPermissions(codes = DdcPermissionCodes.READ)
    @GetMapping
    public ResultRecord<List<DdcConfigVO>> list(DdcConfigQueryRequest request) {
        return ResultRecord.success(configService.list(request));
    }

    @Operation(operationId = "tianshu.ddcConfigController.page")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.page", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.page")
    @RequiresPermissions(codes = DdcPermissionCodes.READ)
    @GetMapping("/page")
    public PageResultRecord<DdcConfigVO> page(
            DdcConfigQueryRequest request,
            PageQuery pageQuery) {
        return DdcAdminPageSupport.result(configService.page(request, pageQuery));
    }

    @Operation(operationId = "tianshu.ddcConfigController.preview")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.preview", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.preview")
    @RequiresPermissions(codes = {DdcPermissionCodes.READ, DdcPermissionCodes.WRITE})
    @PostMapping("/preview")
    public ResponseEntity<ResultRecord<DdcConfigPreviewVO>> preview(@RequestBody @Valid DdcConfigPreviewQuery query) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ResultRecord.success(configService.preview(query)));
    }

    @Operation(operationId = "tianshu.ddcConfigController.create")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.create", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.create")
    @RequiresPermissions(codes = DdcPermissionCodes.WRITE)
    @TianquanDataScope(
            menu = "tianxuan.page.config.items",
            fallbackMenus = {"tianshu.page.configs"},
            action = "tianxuan:config:write",
            fallbackActions = {"tianshu:config:edit"},
            mode = TianquanDataScope.Mode.WRITE
    )
    @PostMapping
    public ResultRecord<DdcConfigVO> create(@RequestBody DdcConfigCreateRequest request,
                                      @RequestParam(name = "operator", defaultValue = "system") String operator,
                                      Authentication authentication) {
        return ResultRecord.success(configService.create(
                request,
                trustedOperator(authentication, operator)
        ));
    }

    @Operation(operationId = "tianshu.ddcConfigController.update")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.update", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.update")
    @RequiresPermissions(codes = DdcPermissionCodes.WRITE)
    @TianquanDataScope(
            menu = "tianxuan.page.config.items",
            fallbackMenus = {"tianshu.page.configs"},
            action = "tianxuan:config:write",
            fallbackActions = {"tianshu:config:edit"},
            mode = TianquanDataScope.Mode.WRITE
    )
    @PutMapping("/{id}")
    public ResultRecord<DdcConfigVO> update(@PathVariable("id") String id,
                                      @RequestBody DdcConfigUpdateRequest request,
                                      @RequestParam(name = "operator", defaultValue = "system") String operator,
                                      Authentication authentication) {
        request.setId(id);
        return ResultRecord.success(configService.update(
                request,
                trustedOperator(authentication, operator)
        ));
    }

    @Operation(operationId = "tianshu.ddcConfigController.delete")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.delete", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.delete")
    @RequiresPermissions(codes = DdcPermissionCodes.WRITE)
    @TianquanDataScope(
            menu = "tianxuan.page.config.items",
            fallbackMenus = {"tianshu.page.configs"},
            action = "tianxuan:config:write",
            fallbackActions = {"tianshu:config:edit"},
            mode = TianquanDataScope.Mode.WRITE
    )
    @DeleteMapping("/{id}")
    public ResultRecord<DdcConfigVO> delete(@PathVariable("id") String id,
                                      @RequestParam(name = "operator", defaultValue = "system") String operator,
                                      @RequestParam(name = "reason", defaultValue = "delete config") String reason,
                                      Authentication authentication) {
        return ResultRecord.success(configService.delete(
                id,
                trustedOperator(authentication, operator),
                reason
        ));
    }

    @Operation(operationId = "tianshu.ddcConfigController.publish")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.publish", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.publish")
    @RequiresPermissions(codes = DdcPermissionCodes.PUBLISH)
    @TianquanDataScope(
            menu = "tianxuan.page.config.items",
            fallbackMenus = {"tianshu.page.configs"},
            action = "tianxuan:config:publish",
            fallbackActions = {"tianshu:config:publish"},
            mode = TianquanDataScope.Mode.WRITE
    )
    @PostMapping("/{id}/publish")
    public ResultRecord<DdcPublishResultVO> publish(@PathVariable("id") String id,
                                              @RequestBody DdcPublishRequest request,
                                              @RequestParam(name = "operator", defaultValue = "system") String operator,
                                              Authentication authentication) {
        return ResultRecord.success(publishService.publishById(
                id, request, trustedOperator(authentication, operator)
        ));
    }

    @Operation(operationId = "tianshu.ddcConfigController.versions")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.versions", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.versions")
    @RequiresPermissions(codes = DdcPermissionCodes.READ)
    @GetMapping("/{id}/versions")
    public ResultRecord<List<DdcConfigVersionVO>> versions(@PathVariable("id") String id) {
        return ResultRecord.success(configService.versions(id));
    }

    @Operation(operationId = "tianshu.ddcConfigController.pageVersions")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.pageVersions", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.pageVersions")
    @RequiresPermissions(codes = DdcPermissionCodes.READ)
    @GetMapping("/{id}/versions/page")
    public PageResultRecord<DdcConfigVersionVO> pageVersions(
            @PathVariable("id") String id,
            PageQuery pageQuery) {
        return DdcAdminPageSupport.result(
                configService.pageVersions(id, pageQuery));
    }

    @Operation(operationId = "tianshu.ddcConfigController.rollback")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PermissionResource(key = "tianshu.api.config.rollback", type = ResourceType.API,
            labelPage = "tianshu.permissions", labelKey = "api.config.rollback")
    @RequiresPermissions(codes = DdcPermissionCodes.WRITE)
    @TianquanDataScope(
            menu = "tianxuan.page.config.items",
            fallbackMenus = {"tianshu.page.configs"},
            action = "tianxuan:config:write",
            fallbackActions = {"tianshu:config:edit"},
            mode = TianquanDataScope.Mode.WRITE
    )
    @PostMapping("/{id}/rollback")
    public ResultRecord<DdcConfigVO> rollback(@PathVariable("id") String id,
                                        @RequestBody DdcConfigRollbackRequest request,
                                        @RequestParam(name = "operator", defaultValue = "system") String operator,
                                        Authentication authentication) {
        request.setConfigId(id);
        return ResultRecord.success(configService.rollback(
                request,
                trustedOperator(authentication, operator)
        ));
    }

    private String trustedOperator(
            Authentication authentication,
            String requestedOperator) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()) {
            throw new IllegalStateException(
                    "Authenticated Tianshu Admin principal is required"
            );
        }
        String actor = auditValue(authentication.getName());
        if (actor.isBlank()) {
            throw new IllegalStateException(
                    "Authenticated Tianshu Admin principal is required"
            );
        }
        String trusted = "user:" + actor;
        if (requestedOperator == null || requestedOperator.isBlank()) {
            return trusted;
        }
        return trusted + " [requested="
                + auditValue(requestedOperator)
                + ']';
    }

    private String auditValue(String value) {
        String normalized = value
                .replaceAll("[\\p{Cntrl}]", " ")
                .trim();
        if (normalized.length() > 128) {
            return normalized.substring(0, 128);
        }
        return normalized;
    }
}
