package top.egon.cola.component.tianshu.admin.modeling;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tianshu/modeling")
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

    @PostMapping("/sync-from-baseline")
    public Map<String, Object> syncFromBaseline(
            HttpServletRequest request,
            @RequestParam(required = false) String module) {
        return ok(service.syncFromBaseline(actorResolver.requireActor(request), module));
    }

    // 1. Currencies
    @GetMapping("/currencies")
    public Map<String, Object> listCurrencies(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String status) {
        return ok(service.listCurrencies(actorResolver.requireActor(request), scope, code, name, status));
    }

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

    @PostMapping("/currencies")
    public Map<String, Object> createCurrency(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createCurrency(actorResolver.requireActor(request), scope, body));
    }

    @PutMapping("/currencies/{id}")
    public Map<String, Object> updateCurrency(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateCurrency(actorResolver.requireActor(request), scope, id, body));
    }

    @DeleteMapping("/currencies/{id}")
    public Map<String, Object> deleteCurrency(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteCurrency(actorResolver.requireActor(request), scope, id);
        return okMessage("币种已删除");
    }

    // 2. Exchange Rates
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

    @PostMapping("/exchange-rates")
    public Map<String, Object> createExchangeRate(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createExchangeRate(actorResolver.requireActor(request), scope, body));
    }

    @PutMapping("/exchange-rates/{id}")
    public Map<String, Object> updateExchangeRate(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateExchangeRate(actorResolver.requireActor(request), scope, id, body));
    }

    @DeleteMapping("/exchange-rates/{id}")
    public Map<String, Object> deleteExchangeRate(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteExchangeRate(actorResolver.requireActor(request), scope, id);
        return okMessage("汇率已删除");
    }

    // 3. Function Types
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

    @PostMapping("/function-types")
    public Map<String, Object> createFunctionType(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createFunctionType(actorResolver.requireActor(request), scope, body));
    }

    @PutMapping("/function-types/{id}")
    public Map<String, Object> updateFunctionType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateFunctionType(actorResolver.requireActor(request), scope, id, body));
    }

    @DeleteMapping("/function-types/{id}")
    public Map<String, Object> deleteFunctionType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteFunctionType(actorResolver.requireActor(request), scope, id);
        return okMessage("职能类型已删除");
    }

    // 4. Admin Regions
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

    @GetMapping("/admin-regions/countries")
    public Map<String, Object> listCountries(
            HttpServletRequest request,
            @RequestParam(required = false) String scope) {
        return ok(service.listCountries(actorResolver.requireActor(request), scope));
    }

    @PostMapping("/admin-regions")
    public Map<String, Object> createAdminRegion(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createAdminRegion(actorResolver.requireActor(request), scope, body));
    }

    @PutMapping("/admin-regions/{id}")
    public Map<String, Object> updateAdminRegion(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateAdminRegion(actorResolver.requireActor(request), scope, id, body));
    }

    @DeleteMapping("/admin-regions/{id}")
    public Map<String, Object> deleteAdminRegion(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteAdminRegion(actorResolver.requireActor(request), scope, id);
        return okMessage("行政区划已删除");
    }

    // 5. Tax ID Types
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

    @PostMapping("/tax-id-types")
    public Map<String, Object> createTaxIdType(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createTaxIdType(actorResolver.requireActor(request), scope, body));
    }

    @PutMapping("/tax-id-types/{id}")
    public Map<String, Object> updateTaxIdType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateTaxIdType(actorResolver.requireActor(request), scope, id, body));
    }

    @DeleteMapping("/tax-id-types/{id}")
    public Map<String, Object> deleteTaxIdType(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteTaxIdType(actorResolver.requireActor(request), scope, id);
        return okMessage("注册与纳税标识已删除");
    }

    // 6. Industries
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

    @PostMapping("/industries")
    public Map<String, Object> createIndustry(
            HttpServletRequest request,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.createIndustry(actorResolver.requireActor(request), scope, body));
    }

    @PutMapping("/industries/{id}")
    public Map<String, Object> updateIndustry(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope,
            @RequestBody Map<String, Object> body) {
        return ok(service.updateIndustry(actorResolver.requireActor(request), scope, id, body));
    }

    @DeleteMapping("/industries/{id}")
    public Map<String, Object> deleteIndustry(
            HttpServletRequest request,
            @PathVariable long id,
            @RequestParam(required = false) String scope) {
        service.deleteIndustry(actorResolver.requireActor(request), scope, id);
        return okMessage("行业分类已删除");
    }
}
