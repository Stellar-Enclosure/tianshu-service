package top.egon.cola.component.tianshu.admin.modeling;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import top.egon.cola.component.yuheng.openapi.annotation.EgonApiCatalog;
import top.egon.cola.component.yuheng.openapi.annotation.EgonGatewayPolicy;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScope;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeAccessDeniedException;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tianshu/modeling")
@Tag(name = "tianshu-admin-tianshu-modeling-controller", description = "TianshuModelingController 主数据建模管理接口组")
@EgonApiCatalog(businessDomainCode = "xingyuan", businessDomainName = "平台治理域", entityDomainCode = "tianshu-admin",
        entityDomainName = "Dynamic Config Center 管理实体域", interfaceGroupCode = "tianshu")
public class TianshuModelingController {

    private final TianshuModelingService service;
    private final TianshuModelingActorResolver actorResolver;

    public TianshuModelingController(
            @Qualifier("tianshuModelingService") TianshuModelingService service,
            @Qualifier("tianshuModelingActorResolver") TianshuModelingActorResolver actorResolver) {
        this.service = service;
        this.actorResolver = actorResolver;
    }

    private static Map<String, Object> ok(Object data) {
        Map<String, Object> env = new LinkedHashMap<>();
        env.put("success", true);
        env.put("code", 200);
        env.put("message", "OK");
        env.put("data", data);
        return env;
    }

    private static Map<String, Object> okMessage(String msg) {
        Map<String, Object> env = new LinkedHashMap<>();
        env.put("success", true);
        env.put("code", 200);
        env.put("message", msg);
        env.put("data", null);
        return env;
    }

    @ExceptionHandler(TianshuModelingException.class)
    public ResponseEntity<Map<String, Object>> handleModelingException(TianshuModelingException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("code", ex.getStatus().value());
        body.put("message", ex.getMessage());
        body.put("data", null);
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    @ExceptionHandler(TianquanDataScopeAccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleDataScopeDenied(TianquanDataScopeAccessDeniedException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("code", HttpStatus.FORBIDDEN.value());
        body.put("status", ex.getCode());
        body.put("message", ex.getMessage());
        body.put("data", null);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @Operation(operationId = "tianshu.tianshuModelingController.syncFromBaseline", summary = "Sync master data modeling baseline")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(
            menu = "tianshu.page.modeling.currencies",
            fallbackMenus = {
                    "tianshu.page.modeling.exchangeRates",
                    "tianshu.page.modeling.functionTypes",
                    "tianshu.page.modeling.adminRegions",
                    "tianshu.page.modeling.taxIdTypes",
                    "tianshu.page.modeling.industries"
            },
            action = "tianshu:currency:sync",
            fallbackActions = {
                    "tianshu:exchangeRate:sync",
                    "tianshu:functionType:sync",
                    "tianshu:adminRegion:sync",
                    "tianshu:taxIdType:sync",
                    "tianshu:industry:sync"
            },
            mode = TianquanDataScope.Mode.WRITE
    )
    @PostMapping("/sync-from-baseline")
    public Map<String, Object> syncFromBaseline(
            HttpServletRequest request,
            @RequestParam(required = false) String module) {
        enforceSpecificSyncAction(module);
        return ok(service.syncFromBaseline(actorResolver.requireActor(request), module));
    }

    private static void enforceSpecificSyncAction(String module) {
        TianquanMeDataScopeVO dsActor = TianquanDataScopeContext.currentActor();
        if (dsActor == null || dsActor.superAdmin() || dsActor.serviceAccount() || module == null || module.isBlank()) {
            return;
        }
        String mod = module.trim().toLowerCase(Locale.ROOT);
        if ("all".equals(mod)) {
            return;
        }
        String requiredAction = switch (mod) {
            case "currencies" -> "tianshu:currency:sync";
            case "exchange-rates", "exchangerates" -> "tianshu:exchangeRate:sync";
            case "function-types", "functiontypes" -> "tianshu:functionType:sync";
            case "admin-regions", "adminregions" -> "tianshu:adminRegion:sync";
            case "tax-id-types", "taxidtypes" -> "tianshu:taxIdType:sync";
            case "industries" -> "tianshu:industry:sync";
            default -> "";
        };
        if (!requiredAction.isEmpty() && !dsActor.hasAction(requiredAction)) {
            throw new TianquanDataScopeAccessDeniedException(
                    "DATA_SCOPE_ACTION_FORBIDDEN",
                    "当前账号缺少操作权限: " + requiredAction
            );
        }
    }

    // 1. Currencies
    @Operation(operationId = "tianshu.tianshuModelingController.listCurrencies", summary = "List currencies")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.currencies")
    @GetMapping("/currencies")
    public Map<String, Object> listCurrencies(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status) {
        return ok(service.listCurrencies(actorResolver.requireActor(request), scope, code, name, status));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.pageCurrencies", summary = "Page currencies")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.currencies")
    @GetMapping("/currencies/page")
    public Map<String, Object> pageCurrencies(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer pageNo,
            @RequestParam(required = false) Integer pageSize) {
        List<Map<String, Object>> all = service.listCurrencies(actorResolver.requireActor(request), scope, code, name, status);
        return ok(service.slicePage(all, pageNo, pageSize));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.createCurrency", summary = "Create currency")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.currencies", action = "tianshu:currency:create", mode = TianquanDataScope.Mode.WRITE)
    @PostMapping("/currencies")
    public Map<String, Object> createCurrency(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createCurrency(actorResolver.requireActor(request), scope, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.updateCurrency", summary = "Update currency")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.currencies", action = "tianshu:currency:edit", mode = TianquanDataScope.Mode.WRITE)
    @PutMapping("/currencies/{id}")
    public Map<String, Object> updateCurrency(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateCurrency(actorResolver.requireActor(request), scope, id, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.deleteCurrency", summary = "Delete currency")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.currencies", action = "tianshu:currency:delete", mode = TianquanDataScope.Mode.WRITE)
    @DeleteMapping("/currencies/{id}")
    public Map<String, Object> deleteCurrency(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteCurrency(actorResolver.requireActor(request), scope, id);
        return okMessage("币种已删除");
    }

    // 2. Exchange Rates
    @Operation(operationId = "tianshu.tianshuModelingController.listExchangeRates", summary = "List exchange rates")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.exchangeRates")
    @GetMapping("/exchange-rates")
    public Map<String, Object> listExchangeRates(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String rateType,
            @RequestParam(required = false) String sourceCurrency,
            @RequestParam(required = false) String targetCurrency,
            @RequestParam(required = false) String status) {
        return ok(service.listExchangeRates(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, rateType, sourceCurrency, targetCurrency, status));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.pageExchangeRates", summary = "Page exchange rates")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.exchangeRates")
    @GetMapping("/exchange-rates/page")
    public Map<String, Object> pageExchangeRates(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String rateType,
            @RequestParam(required = false) String sourceCurrency,
            @RequestParam(required = false) String targetCurrency,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer pageNo,
            @RequestParam(required = false) Integer pageSize) {
        List<Map<String, Object>> all = service.listExchangeRates(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, rateType, sourceCurrency, targetCurrency, status);
        return ok(service.slicePage(all, pageNo, pageSize));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.createExchangeRate", summary = "Create exchange rate")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.exchangeRates", action = "tianshu:exchangeRate:create", mode = TianquanDataScope.Mode.WRITE)
    @PostMapping("/exchange-rates")
    public Map<String, Object> createExchangeRate(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createExchangeRate(actorResolver.requireActor(request), scope, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.updateExchangeRate", summary = "Update exchange rate")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.exchangeRates", action = "tianshu:exchangeRate:edit", mode = TianquanDataScope.Mode.WRITE)
    @PutMapping("/exchange-rates/{id}")
    public Map<String, Object> updateExchangeRate(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateExchangeRate(actorResolver.requireActor(request), scope, id, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.deleteExchangeRate", summary = "Delete exchange rate")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.exchangeRates", action = "tianshu:exchangeRate:delete", mode = TianquanDataScope.Mode.WRITE)
    @DeleteMapping("/exchange-rates/{id}")
    public Map<String, Object> deleteExchangeRate(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteExchangeRate(actorResolver.requireActor(request), scope, id);
        return okMessage("汇率已删除");
    }

    // 3. Function Types
    @Operation(operationId = "tianshu.tianshuModelingController.listFunctionTypes", summary = "List function types")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.functionTypes")
    @GetMapping("/function-types")
    public Map<String, Object> listFunctionTypes(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status) {
        return ok(service.listFunctionTypes(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, code, name, status));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.pageFunctionTypes", summary = "Page function types")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.functionTypes")
    @GetMapping("/function-types/page")
    public Map<String, Object> pageFunctionTypes(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer pageNo,
            @RequestParam(required = false) Integer pageSize) {
        List<Map<String, Object>> all = service.listFunctionTypes(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, code, name, status);
        return ok(service.slicePage(all, pageNo, pageSize));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.createFunctionType", summary = "Create function type")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.functionTypes", action = "tianshu:functionType:create", mode = TianquanDataScope.Mode.WRITE)
    @PostMapping("/function-types")
    public Map<String, Object> createFunctionType(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createFunctionType(actorResolver.requireActor(request), scope, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.updateFunctionType", summary = "Update function type")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.functionTypes", action = "tianshu:functionType:edit", mode = TianquanDataScope.Mode.WRITE)
    @PutMapping("/function-types/{id}")
    public Map<String, Object> updateFunctionType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateFunctionType(actorResolver.requireActor(request), scope, id, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.deleteFunctionType", summary = "Delete function type")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.functionTypes", action = "tianshu:functionType:delete", mode = TianquanDataScope.Mode.WRITE)
    @DeleteMapping("/function-types/{id}")
    public Map<String, Object> deleteFunctionType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteFunctionType(actorResolver.requireActor(request), scope, id);
        return okMessage("职能类型已删除");
    }

    // 4. Admin Regions
    @Operation(operationId = "tianshu.tianshuModelingController.listAdminRegions", summary = "List administrative regions")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.adminRegions")
    @GetMapping("/admin-regions")
    public Map<String, Object> listAdminRegions(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(required = false) Integer levelNo,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status) {
        return ok(service.listAdminRegions(
                actorResolver.requireActor(request), scope, countryCode, levelNo, code, name, status));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.pageAdminRegions", summary = "Page administrative regions")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.adminRegions")
    @GetMapping("/admin-regions/page")
    public Map<String, Object> pageAdminRegions(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(required = false) Integer levelNo,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer pageNo,
            @RequestParam(required = false) Integer pageSize) {
        List<Map<String, Object>> all = service.listAdminRegions(
                actorResolver.requireActor(request), scope, countryCode, levelNo, code, name, status);
        return ok(service.slicePage(all, pageNo, pageSize));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.listCountries", summary = "List countries")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(
            menu = "tianshu.page.modeling.adminRegions",
            fallbackMenus = {
                    "tianshu.page.modeling.exchangeRates",
                    "tianshu.page.modeling.functionTypes",
                    "tianshu.page.modeling.taxIdTypes",
                    "tianshu.page.modeling.industries"
            }
    )
    @GetMapping("/admin-regions/countries")
    public Map<String, Object> listCountries(
            HttpServletRequest request,
            @RequestParam(required = false) String scope) {
        return ok(service.listCountries(actorResolver.requireActor(request), scope));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.createAdminRegion", summary = "Create administrative region")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.adminRegions", action = "tianshu:adminRegion:create", mode = TianquanDataScope.Mode.WRITE)
    @PostMapping("/admin-regions")
    public Map<String, Object> createAdminRegion(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createAdminRegion(actorResolver.requireActor(request), scope, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.updateAdminRegion", summary = "Update administrative region")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.adminRegions", action = "tianshu:adminRegion:edit", mode = TianquanDataScope.Mode.WRITE)
    @PutMapping("/admin-regions/{id}")
    public Map<String, Object> updateAdminRegion(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateAdminRegion(actorResolver.requireActor(request), scope, id, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.deleteAdminRegion", summary = "Delete administrative region")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.adminRegions", action = "tianshu:adminRegion:delete", mode = TianquanDataScope.Mode.WRITE)
    @DeleteMapping("/admin-regions/{id}")
    public Map<String, Object> deleteAdminRegion(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteAdminRegion(actorResolver.requireActor(request), scope, id);
        return okMessage("行政区划已删除");
    }

    // 5. Tax ID Types
    @Operation(operationId = "tianshu.tianshuModelingController.listTaxIdTypes", summary = "List tax ID types")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.taxIdTypes")
    @GetMapping("/tax-id-types")
    public Map<String, Object> listTaxIdTypes(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String idCategory,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status) {
        return ok(service.listTaxIdTypes(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, idCategory, code, name, status));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.pageTaxIdTypes", summary = "Page tax ID types")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.taxIdTypes")
    @GetMapping("/tax-id-types/page")
    public Map<String, Object> pageTaxIdTypes(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String idCategory,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer pageNo,
            @RequestParam(required = false) Integer pageSize) {
        List<Map<String, Object>> all = service.listTaxIdTypes(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, idCategory, code, name, status);
        return ok(service.slicePage(all, pageNo, pageSize));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.createTaxIdType", summary = "Create tax ID type")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.taxIdTypes", action = "tianshu:taxIdType:create", mode = TianquanDataScope.Mode.WRITE)
    @PostMapping("/tax-id-types")
    public Map<String, Object> createTaxIdType(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createTaxIdType(actorResolver.requireActor(request), scope, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.updateTaxIdType", summary = "Update tax ID type")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.taxIdTypes", action = "tianshu:taxIdType:edit", mode = TianquanDataScope.Mode.WRITE)
    @PutMapping("/tax-id-types/{id}")
    public Map<String, Object> updateTaxIdType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateTaxIdType(actorResolver.requireActor(request), scope, id, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.deleteTaxIdType", summary = "Delete tax ID type")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.taxIdTypes", action = "tianshu:taxIdType:delete", mode = TianquanDataScope.Mode.WRITE)
    @DeleteMapping("/tax-id-types/{id}")
    public Map<String, Object> deleteTaxIdType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteTaxIdType(actorResolver.requireActor(request), scope, id);
        return okMessage("注册与纳税标识已删除");
    }

    // 6. Industries
    @Operation(operationId = "tianshu.tianshuModelingController.listIndustries", summary = "List industries")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.industries")
    @GetMapping("/industries")
    public Map<String, Object> listIndustries(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String standardName,
            @RequestParam(required = false) Integer levelNo,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status) {
        return ok(service.listIndustries(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, standardName, levelNo, code, name, status));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.pageIndustries", summary = "Page industries")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.industries")
    @GetMapping("/industries/page")
    public Map<String, Object> pageIndustries(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String countryCode,
            @RequestParam(defaultValue = "false") boolean includeGlobal,
            @RequestParam(required = false) String standardName,
            @RequestParam(required = false) Integer levelNo,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer pageNo,
            @RequestParam(required = false) Integer pageSize) {
        List<Map<String, Object>> all = service.listIndustries(
                actorResolver.requireActor(request), scope, countryCode, includeGlobal, standardName, levelNo, code, name, status);
        return ok(service.slicePage(all, pageNo, pageSize));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.createIndustry", summary = "Create industry")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.industries", action = "tianshu:industry:create", mode = TianquanDataScope.Mode.WRITE)
    @PostMapping("/industries")
    public Map<String, Object> createIndustry(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createIndustry(actorResolver.requireActor(request), scope, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.updateIndustry", summary = "Update industry")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.industries", action = "tianshu:industry:edit", mode = TianquanDataScope.Mode.WRITE)
    @PutMapping("/industries/{id}")
    public Map<String, Object> updateIndustry(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateIndustry(actorResolver.requireActor(request), scope, id, body));
    }

    @Operation(operationId = "tianshu.tianshuModelingController.deleteIndustry", summary = "Delete industry")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @TianquanDataScope(menu = "tianshu.page.modeling.industries", action = "tianshu:industry:delete", mode = TianquanDataScope.Mode.WRITE)
    @DeleteMapping("/industries/{id}")
    public Map<String, Object> deleteIndustry(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteIndustry(actorResolver.requireActor(request), scope, id);
        return okMessage("行业分类已删除");
    }
}
