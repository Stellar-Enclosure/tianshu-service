package top.egon.cola.component.tianshu.admin.modeling;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeSqlHelper;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeSqlHelper.SqlColumns;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service("tianshuModelingService")
public class TianshuModelingService {

    private static final long PLATFORM_TENANT_ID = 0L;

    private final JdbcTemplate jdbc;
    private final Set<Long> initializedTenantsCache = ConcurrentHashMap.newKeySet();

    public TianshuModelingService(@Qualifier("tianshuModelingJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private long resolveTargetTenantId(TianshuModelingActor actor, String scope) {
        String normalizedScope = str(scope);
        if ("PLATFORM".equalsIgnoreCase(normalizedScope) || "BASELINE".equalsIgnoreCase(normalizedScope)) {
            actor.requireSuperAdmin();
            return PLATFORM_TENANT_ID;
        }
        ensureTenantInitialized(actor.tenantId(), actor.userId());
        return actor.tenantId();
    }

    private boolean isPlatformScope(long tid) {
        return tid == PLATFORM_TENANT_ID;
    }

    private void assertRowWriteAllowed(String tableName, long tid, long id, String notFoundMessage) {
        if (isPlatformScope(tid)) {
            return;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT org_id, dept_id, create_user, create_user_id FROM " + tableName
                        + " WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                id, tid);
        if (rows.isEmpty()) {
            throw TianshuModelingException.notFound(notFoundMessage);
        }
        Map<String, Object> row = rows.getFirst();
        TianquanDataScopeContext.assertWriteAllowed(
                toLong(row.get("org_id")),
                toLong(row.get("dept_id")),
                toLong(row.get("create_user")),
                str(row.get("create_user_id"))
        );
    }

    private static String resolveCreateUserId(TianshuModelingActor actor) {
        String fallback = (actor.username() != null && !actor.username().isBlank())
                ? actor.username().trim()
                : (actor.userId() != null ? String.valueOf(actor.userId()) : "");
        return TianquanDataScopeSqlHelper.currentCreateUserId(fallback);
    }

    public void ensureTenantInitialized(long tenantId, Long operatorUserId) {
        if (tenantId <= 0 || initializedTenantsCache.contains(tenantId)) {
            return;
        }
        synchronized (this) {
            if (initializedTenantsCache.contains(tenantId)) {
                return;
            }
            Integer exists = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM ts_modeling_tenant_init WHERE tenant_id = ?",
                    Integer.class, tenantId);
            if (exists == null || exists == 0) {
                Map<String, Integer> counts = deriveTenantMasterData(tenantId, operatorUserId, null);
                jdbc.update("INSERT INTO ts_modeling_tenant_init (tenant_id) VALUES (?) ON CONFLICT DO NOTHING", tenantId);
                log.info("Auto-derived enterprise modeling master data for tenantId={}: {}", tenantId, counts);
            }
            initializedTenantsCache.add(tenantId);
        }
    }

    public Map<String, Integer> deriveTenantMasterData(long tenantId, Long operatorUserId, String module) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (tenantId <= 0) {
            return counts;
        }
        String mod = str(module).toLowerCase(Locale.ROOT);
        boolean all = mod.isEmpty() || "all".equals(mod);

        if (all || "currencies".equals(mod)) {
            int n = jdbc.update(
                    "INSERT INTO ts_currency (tenant_id, code, name, name_en, symbol, decimal_places, is_base, sort_order, status, note, source_template_id, is_preset, create_user, update_user) "
                            + "SELECT ?, b.code, b.name, b.name_en, b.symbol, b.decimal_places, b.is_base, b.sort_order, b.status, b.note, b.id, TRUE, ?, ? "
                            + "FROM ts_currency b "
                            + "WHERE b.tenant_id = 0 AND b.deleted = FALSE "
                            + "  AND NOT EXISTS (SELECT 1 FROM ts_currency c WHERE c.tenant_id = ? AND c.code = b.code AND c.deleted = FALSE)",
                    tenantId, operatorUserId, operatorUserId, tenantId);
            counts.put("currencies", n);
        }

        if (all || "exchange-rates".equals(mod) || "exchangerates".equals(mod)) {
            int n = jdbc.update(
                    "INSERT INTO ts_exchange_rate (tenant_id, country_code, rate_type, source_currency, target_currency, rate, effective_date, expire_date, status, note, source_template_id, is_preset, create_user, update_user) "
                            + "SELECT ?, b.country_code, b.rate_type, b.source_currency, b.target_currency, b.rate, b.effective_date, b.expire_date, b.status, b.note, b.id, TRUE, ?, ? "
                            + "FROM ts_exchange_rate b "
                            + "WHERE b.tenant_id = 0 AND b.deleted = FALSE "
                            + "  AND NOT EXISTS (SELECT 1 FROM ts_exchange_rate e WHERE e.tenant_id = ? AND e.country_code = b.country_code AND e.rate_type = b.rate_type AND e.source_currency = b.source_currency AND e.target_currency = b.target_currency AND e.effective_date = b.effective_date AND e.deleted = FALSE)",
                    tenantId, operatorUserId, operatorUserId, tenantId);
            counts.put("exchangeRates", n);
        }

        if (all || "function-types".equals(mod) || "functiontypes".equals(mod)) {
            int n = jdbc.update(
                    "INSERT INTO ts_org_function_type (tenant_id, country_code, code, name, description, sort_order, status, source_template_id, is_preset, create_user, update_user) "
                            + "SELECT ?, b.country_code, b.code, b.name, b.description, b.sort_order, b.status, b.id, TRUE, ?, ? "
                            + "FROM ts_org_function_type b "
                            + "WHERE b.tenant_id = 0 AND b.deleted = FALSE "
                            + "  AND NOT EXISTS (SELECT 1 FROM ts_org_function_type f WHERE f.tenant_id = ? AND f.country_code = b.country_code AND f.code = b.code AND f.deleted = FALSE)",
                    tenantId, operatorUserId, operatorUserId, tenantId);
            counts.put("functionTypes", n);
        }

        if (all || "admin-regions".equals(mod) || "adminregions".equals(mod)) {
            int n = jdbc.update(
                    "INSERT INTO ts_admin_region (tenant_id, country_code, parent_id, parent_code, code, name, name_en, level_no, postal_prefix, sort_order, status, source_template_id, is_preset, create_user, update_user) "
                            + "SELECT ?, b.country_code, NULL, b.parent_code, b.code, b.name, b.name_en, b.level_no, b.postal_prefix, b.sort_order, b.status, b.id, TRUE, ?, ? "
                            + "FROM ts_admin_region b "
                            + "WHERE b.tenant_id = 0 AND b.deleted = FALSE "
                            + "  AND NOT EXISTS (SELECT 1 FROM ts_admin_region r WHERE r.tenant_id = ? AND r.code = b.code AND r.deleted = FALSE)",
                    tenantId, operatorUserId, operatorUserId, tenantId);
            remapTreeParentIds("ts_admin_region", tenantId);
            counts.put("adminRegions", n);
        }

        if (all || "tax-id-types".equals(mod) || "taxidtypes".equals(mod)) {
            int n = jdbc.update(
                    "INSERT INTO ts_tax_id_type (tenant_id, country_code, code, name, id_category, format_pattern, sample_value, description, sort_order, status, source_template_id, is_preset, create_user, update_user) "
                            + "SELECT ?, b.country_code, b.code, b.name, b.id_category, b.format_pattern, b.sample_value, b.description, b.sort_order, b.status, b.id, TRUE, ?, ? "
                            + "FROM ts_tax_id_type b "
                            + "WHERE b.tenant_id = 0 AND b.deleted = FALSE "
                            + "  AND NOT EXISTS (SELECT 1 FROM ts_tax_id_type x WHERE x.tenant_id = ? AND x.country_code = b.country_code AND x.code = b.code AND x.deleted = FALSE)",
                    tenantId, operatorUserId, operatorUserId, tenantId);
            counts.put("taxIdTypes", n);
        }

        if (all || "industries".equals(mod)) {
            int n = jdbc.update(
                    "INSERT INTO ts_industry (tenant_id, country_code, standard_name, parent_id, parent_code, code, name, name_en, level_no, sort_order, status, source_template_id, is_preset, create_user, update_user) "
                            + "SELECT ?, b.country_code, b.standard_name, NULL, b.parent_code, b.code, b.name, b.name_en, b.level_no, b.sort_order, b.status, b.id, TRUE, ?, ? "
                            + "FROM ts_industry b "
                            + "WHERE b.tenant_id = 0 AND b.deleted = FALSE "
                            + "  AND NOT EXISTS (SELECT 1 FROM ts_industry i WHERE i.tenant_id = ? AND i.code = b.code AND i.deleted = FALSE)",
                    tenantId, operatorUserId, operatorUserId, tenantId);
            remapTreeParentIds("ts_industry", tenantId);
            counts.put("industries", n);
        }

        if (all) {
            jdbc.update("INSERT INTO ts_modeling_tenant_init (tenant_id) VALUES (?) ON CONFLICT DO NOTHING", tenantId);
            initializedTenantsCache.add(tenantId);
        }
        return counts;
    }

    private void remapTreeParentIds(String tableName, long tenantId) {
        List<Map<String, Object>> allRows = jdbc.queryForList(
                "SELECT id, code, parent_id, parent_code FROM " + tableName + " WHERE tenant_id = ? AND deleted = FALSE ORDER BY id",
                tenantId);
        Map<String, Long> codeToId = new HashMap<>();
        for (Map<String, Object> row : allRows) {
            codeToId.putIfAbsent(str(row.get("code")), toLong(row.get("id")));
        }
        for (Map<String, Object> row : allRows) {
            if (row.get("parent_id") != null) continue;
            String parentCode = str(row.get("parent_code"));
            if (parentCode.isEmpty()) continue;
            Long resolvedParentId = codeToId.get(parentCode);
            if (resolvedParentId != null) {
                jdbc.update("UPDATE " + tableName + " SET parent_id = ? WHERE id = ? AND tenant_id = ?",
                        resolvedParentId, toLong(row.get("id")), tenantId);
            }
        }
    }

    public Map<String, Object> syncFromBaseline(TianshuModelingActor actor, String module) {
        Map<String, Integer> derived = deriveTenantMasterData(actor.tenantId(), actor.userId(), module);
        int total = derived.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("tenantId", actor.tenantId());
        res.put("module", strOrDefault(module, "ALL"));
        res.put("totalSynced", total);
        res.put("derived", derived);
        return res;
    }

    public Map<String, Object> slicePage(List<Map<String, Object>> all, Integer pageNoRaw, Integer pageSizeRaw) {
        int pageNo = pageNoRaw == null || pageNoRaw < 1 ? 1 : pageNoRaw;
        int pageSize = pageSizeRaw == null || pageSizeRaw < 1 ? 10 : Math.min(pageSizeRaw, 100);
        int total = all.size();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / pageSize);
        int from = Math.min((pageNo - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        List<Map<String, Object>> records = all.subList(from, to);

        Map<String, Object> page = new LinkedHashMap<>();
        page.put("pageNo", pageNo);
        page.put("pageSize", pageSize);
        page.put("total", total);
        page.put("totalPages", totalPages);
        page.put("hasPrevious", pageNo > 1 && total > 0);
        page.put("hasNext", pageNo < totalPages);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("records", records);
        out.put("page", page);
        return out;
    }

    // =========================================================================
    // 1. Currencies
    // =========================================================================
    public List<Map<String, Object>> listCurrencies(TianshuModelingActor actor, String scope, String code, String name, String status) {
        long tid = resolveTargetTenantId(actor, scope);
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id, code, name, name_en, symbol, decimal_places, is_base, sort_order, status, note, source_template_id, is_preset, update_time "
                        + "FROM ts_currency WHERE tenant_id = ? AND deleted = FALSE ");
        List<Object> params = new ArrayList<>();
        params.add(tid);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeSqlHelper.appendReadPredicate(sql, params, SqlColumns.standard(""));
        }
        sql.append("ORDER BY sort_order, code");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql.toString(), params.toArray())) {
            if (!matches(r.get("code"), code) || !matches(r.get("name"), name) || !matchesExact(r.get("status"), status)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("tenantId", r.get("tenant_id"));
            m.put("code", str(r.get("code")));
            m.put("name", str(r.get("name")));
            m.put("nameEn", str(r.get("name_en")));
            m.put("symbol", str(r.get("symbol")));
            m.put("decimalPlaces", toInt(r.get("decimal_places"), 2));
            m.put("isBase", toBool(r.get("is_base"), false));
            m.put("sortOrder", toInt(r.get("sort_order"), 100));
            m.put("status", str(r.get("status")));
            m.put("note", str(r.get("note")));
            m.put("sourceTemplateId", r.get("source_template_id"));
            m.put("isPreset", toBool(r.get("is_preset"), false));
            m.put("updatedAt", isoUtc(r.get("update_time")));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> createCurrency(TianshuModelingActor actor, String scope, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        long orgId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentOrgId();
        long deptId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentDeptId();
        String createUserId = isPlatformScope(tid) ? "" : resolveCreateUserId(actor);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeContext.assertTargetWriteAllowed(orgId, deptId);
        }
        String code = upperCode(body, "code", "币种编码不能为空");
        String name = requireText(body, "name", "币种名称不能为空");
        int decimals = toInt(body.get("decimalPlaces"), 2);
        if (decimals < 0 || decimals > 6) throw TianshuModelingException.badRequest("小数精度必须在 0 到 6 之间");
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_currency WHERE tenant_id = ? AND code = ? AND deleted = FALSE",
                Integer.class, tid, code);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("币种编码已存在: " + code);
        boolean isBase = toBool(body.get("isBase"), false);
        if (isBase) {
            jdbc.update("UPDATE ts_currency SET is_base = FALSE WHERE tenant_id = ? AND deleted = FALSE", tid);
        }
        long id = insertReturningId(
                "INSERT INTO ts_currency (tenant_id, code, name, name_en, symbol, decimal_places, is_base, sort_order, status, note, is_preset, create_user, update_user, org_id, dept_id, create_user_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                tid, code, name, str(body.get("nameEn")), str(body.get("symbol")), decimals, isBase,
                toInt(body.get("sortOrder"), 100), strOrDefault(body.get("status"), "ACTIVE"), str(body.get("note")),
                isPlatformScope(tid), actor.userId(), actor.userId(), orgId, deptId, createUserId);
        return Map.of("id", id, "code", code, "name", name);
    }

    public Map<String, Object> updateCurrency(TianshuModelingActor actor, String scope, long id, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_currency", tid, id, "币种记录不存在");
        String code = upperCode(body, "code", "币种编码不能为空");
        String name = requireText(body, "name", "币种名称不能为空");
        int decimals = toInt(body.get("decimalPlaces"), 2);
        if (decimals < 0 || decimals > 6) throw TianshuModelingException.badRequest("小数精度必须在 0 到 6 之间");
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_currency WHERE tenant_id = ? AND code = ? AND id <> ? AND deleted = FALSE",
                Integer.class, tid, code, id);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("币种编码已存在: " + code);
        boolean isBase = toBool(body.get("isBase"), false);
        if (isBase) {
            jdbc.update("UPDATE ts_currency SET is_base = FALSE WHERE tenant_id = ? AND id <> ? AND deleted = FALSE", tid, id);
        }
        int updated = jdbc.update(
                "UPDATE ts_currency SET code = ?, name = ?, name_en = ?, symbol = ?, decimal_places = ?, is_base = ?, sort_order = ?, status = ?, note = ?, update_user = ?, update_time = CURRENT_TIMESTAMP "
                        + "WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                code, name, str(body.get("nameEn")), str(body.get("symbol")), decimals, isBase,
                toInt(body.get("sortOrder"), 100), strOrDefault(body.get("status"), "ACTIVE"), str(body.get("note")),
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("币种记录不存在");
        return Map.of("id", id, "code", code, "name", name);
    }

    public void deleteCurrency(TianshuModelingActor actor, String scope, long id) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_currency", tid, id, "币种记录不存在");
        int updated = jdbc.update(
                "UPDATE ts_currency SET deleted = TRUE, update_user = ?, update_time = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("币种记录不存在");
    }

    // =========================================================================
    // 2. Exchange Rates
    // =========================================================================
    public List<Map<String, Object>> listExchangeRates(TianshuModelingActor actor, String scope, String countryCode, boolean includeGlobal,
                                                       String rateType, String sourceCurrency, String targetCurrency, String status) {
        long tid = resolveTargetTenantId(actor, scope);
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id, country_code, rate_type, source_currency, target_currency, rate, effective_date, expire_date, status, note, source_template_id, is_preset, update_time "
                        + "FROM ts_exchange_rate WHERE tenant_id = ? AND deleted = FALSE ");
        List<Object> params = new ArrayList<>();
        params.add(tid);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeSqlHelper.appendReadPredicate(sql, params, SqlColumns.standard(""));
        }
        sql.append("ORDER BY country_code, effective_date DESC, id DESC");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql.toString(), params.toArray())) {
            if (!matchesCountry(r.get("country_code"), countryCode, includeGlobal)) continue;
            if (!matchesExact(r.get("rate_type"), rateType)
                    || !matchesExact(r.get("source_currency"), sourceCurrency)
                    || !matchesExact(r.get("target_currency"), targetCurrency)
                    || !matchesExact(r.get("status"), status)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("tenantId", r.get("tenant_id"));
            m.put("countryCode", str(r.get("country_code")));
            m.put("rateType", str(r.get("rate_type")));
            m.put("sourceCurrency", str(r.get("source_currency")));
            m.put("targetCurrency", str(r.get("target_currency")));
            m.put("rate", r.get("rate") instanceof BigDecimal bd ? bd.stripTrailingZeros().toPlainString() : str(r.get("rate")));
            m.put("effectiveDate", str(r.get("effective_date")));
            m.put("expireDate", str(r.get("expire_date")));
            m.put("status", str(r.get("status")));
            m.put("note", str(r.get("note")));
            m.put("sourceTemplateId", r.get("source_template_id"));
            m.put("isPreset", toBool(r.get("is_preset"), false));
            m.put("updatedAt", isoUtc(r.get("update_time")));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> createExchangeRate(TianshuModelingActor actor, String scope, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        long orgId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentOrgId();
        long deptId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentDeptId();
        String createUserId = isPlatformScope(tid) ? "" : resolveCreateUserId(actor);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeContext.assertTargetWriteAllowed(orgId, deptId);
        }
        String countryCode = strOrDefault(body.get("countryCode"), "GLOBAL").toUpperCase(Locale.ROOT);
        String rateType = strOrDefault(body.get("rateType"), "ACCOUNTING").toUpperCase(Locale.ROOT);
        String src = upperCode(body, "sourceCurrency", "源币种不能为空");
        String tgt = upperCode(body, "targetCurrency", "目标币种不能为空");
        if (src.equals(tgt)) throw TianshuModelingException.badRequest("源币种与目标币种不能相同");
        BigDecimal rate = toDecimal(body.get("rate"), "汇率值必须为大于 0 的数字");
        if (rate.compareTo(BigDecimal.ZERO) <= 0) throw TianshuModelingException.badRequest("汇率值必须大于 0");
        String effectiveDate = requireText(body, "effectiveDate", "生效日期不能为空");
        long id = insertReturningId(
                "INSERT INTO ts_exchange_rate (tenant_id, country_code, rate_type, source_currency, target_currency, rate, effective_date, expire_date, status, note, is_preset, create_user, update_user, org_id, dept_id, create_user_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                tid, countryCode, rateType, src, tgt, rate, effectiveDate, str(body.get("expireDate")),
                strOrDefault(body.get("status"), "ACTIVE"), str(body.get("note")),
                isPlatformScope(tid), actor.userId(), actor.userId(), orgId, deptId, createUserId);
        return Map.of("id", id, "sourceCurrency", src, "targetCurrency", tgt);
    }

    public Map<String, Object> updateExchangeRate(TianshuModelingActor actor, String scope, long id, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_exchange_rate", tid, id, "汇率记录不存在");
        String countryCode = strOrDefault(body.get("countryCode"), "GLOBAL").toUpperCase(Locale.ROOT);
        String rateType = strOrDefault(body.get("rateType"), "ACCOUNTING").toUpperCase(Locale.ROOT);
        String src = upperCode(body, "sourceCurrency", "源币种不能为空");
        String tgt = upperCode(body, "targetCurrency", "目标币种不能为空");
        if (src.equals(tgt)) throw TianshuModelingException.badRequest("源币种与目标币种不能相同");
        BigDecimal rate = toDecimal(body.get("rate"), "汇率值必须为大于 0 的数字");
        if (rate.compareTo(BigDecimal.ZERO) <= 0) throw TianshuModelingException.badRequest("汇率值必须大于 0");
        String effectiveDate = requireText(body, "effectiveDate", "生效日期不能为空");
        int updated = jdbc.update(
                "UPDATE ts_exchange_rate SET country_code = ?, rate_type = ?, source_currency = ?, target_currency = ?, rate = ?, effective_date = ?, expire_date = ?, status = ?, note = ?, update_user = ?, update_time = CURRENT_TIMESTAMP "
                        + "WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                countryCode, rateType, src, tgt, rate, effectiveDate, str(body.get("expireDate")),
                strOrDefault(body.get("status"), "ACTIVE"), str(body.get("note")),
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("汇率记录不存在");
        return Map.of("id", id, "sourceCurrency", src, "targetCurrency", tgt);
    }

    public void deleteExchangeRate(TianshuModelingActor actor, String scope, long id) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_exchange_rate", tid, id, "汇率记录不存在");
        int updated = jdbc.update(
                "UPDATE ts_exchange_rate SET deleted = TRUE, update_user = ?, update_time = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("汇率记录不存在");
    }

    // =========================================================================
    // 3. Function Types
    // =========================================================================
    public List<Map<String, Object>> listFunctionTypes(TianshuModelingActor actor, String scope, String countryCode, boolean includeGlobal,
                                                       String code, String name, String status) {
        long tid = resolveTargetTenantId(actor, scope);
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id, country_code, code, name, description, sort_order, status, source_template_id, is_preset, update_time "
                        + "FROM ts_org_function_type WHERE tenant_id = ? AND deleted = FALSE ");
        List<Object> params = new ArrayList<>();
        params.add(tid);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeSqlHelper.appendReadPredicate(sql, params, SqlColumns.standard(""));
        }
        sql.append("ORDER BY sort_order, id");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql.toString(), params.toArray())) {
            if (!matchesCountry(r.get("country_code"), countryCode, includeGlobal)) continue;
            if (!matches(r.get("code"), code) || !matches(r.get("name"), name) || !matchesExact(r.get("status"), status)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("tenantId", r.get("tenant_id"));
            m.put("countryCode", str(r.get("country_code")));
            m.put("code", str(r.get("code")));
            m.put("name", str(r.get("name")));
            m.put("description", str(r.get("description")));
            m.put("sortOrder", toInt(r.get("sort_order"), 100));
            m.put("status", str(r.get("status")));
            m.put("sourceTemplateId", r.get("source_template_id"));
            m.put("isPreset", toBool(r.get("is_preset"), false));
            m.put("updatedAt", isoUtc(r.get("update_time")));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> createFunctionType(TianshuModelingActor actor, String scope, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        long orgId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentOrgId();
        long deptId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentDeptId();
        String createUserId = isPlatformScope(tid) ? "" : resolveCreateUserId(actor);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeContext.assertTargetWriteAllowed(orgId, deptId);
        }
        String countryCode = strOrDefault(body.get("countryCode"), "GLOBAL").toUpperCase(Locale.ROOT);
        String code = upperCode(body, "code", "职能编码不能为空");
        String name = requireText(body, "name", "职能名称不能为空");
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_org_function_type WHERE tenant_id = ? AND country_code = ? AND code = ? AND deleted = FALSE",
                Integer.class, tid, countryCode, code);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("该国家/地区下职能编码已存在: " + code);
        long id = insertReturningId(
                "INSERT INTO ts_org_function_type (tenant_id, country_code, code, name, description, sort_order, status, is_preset, create_user, update_user, org_id, dept_id, create_user_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                tid, countryCode, code, name, str(body.get("description")), toInt(body.get("sortOrder"), 100),
                strOrDefault(body.get("status"), "ACTIVE"), isPlatformScope(tid), actor.userId(), actor.userId(),
                orgId, deptId, createUserId);
        return Map.of("id", id, "code", code, "name", name);
    }

    public Map<String, Object> updateFunctionType(TianshuModelingActor actor, String scope, long id, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_org_function_type", tid, id, "职能类型不存在");
        String countryCode = strOrDefault(body.get("countryCode"), "GLOBAL").toUpperCase(Locale.ROOT);
        String code = upperCode(body, "code", "职能编码不能为空");
        String name = requireText(body, "name", "职能名称不能为空");
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_org_function_type WHERE tenant_id = ? AND country_code = ? AND code = ? AND id <> ? AND deleted = FALSE",
                Integer.class, tid, countryCode, code, id);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("该国家/地区下职能编码已存在: " + code);
        int updated = jdbc.update(
                "UPDATE ts_org_function_type SET country_code = ?, code = ?, name = ?, description = ?, sort_order = ?, status = ?, update_user = ?, update_time = CURRENT_TIMESTAMP "
                        + "WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                countryCode, code, name, str(body.get("description")), toInt(body.get("sortOrder"), 100),
                strOrDefault(body.get("status"), "ACTIVE"), actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("职能类型不存在");
        return Map.of("id", id, "code", code, "name", name);
    }

    public void deleteFunctionType(TianshuModelingActor actor, String scope, long id) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_org_function_type", tid, id, "职能类型不存在");
        int updated = jdbc.update(
                "UPDATE ts_org_function_type SET deleted = TRUE, update_user = ?, update_time = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("职能类型不存在");
    }

    // =========================================================================
    // 4. Administrative Regions
    // =========================================================================
    public List<Map<String, Object>> listAdminRegions(TianshuModelingActor actor, String scope, String countryCode,
                                                      Integer levelNo, String code, String name, String status) {
        long tid = resolveTargetTenantId(actor, scope);
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id, country_code, parent_id, parent_code, code, name, name_en, level_no, postal_prefix, sort_order, status, source_template_id, is_preset, update_time "
                        + "FROM ts_admin_region WHERE tenant_id = ? AND deleted = FALSE ");
        List<Object> params = new ArrayList<>();
        params.add(tid);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeSqlHelper.appendReadPredicate(sql, params, SqlColumns.standard(""));
        }
        sql.append("ORDER BY country_code, level_no, sort_order, id");
        List<Map<String, Object>> allRows = jdbc.queryForList(sql.toString(), params.toArray());
        Map<Long, String> idToName = new HashMap<>();
        for (Map<String, Object> r : allRows) {
            idToName.put(toLong(r.get("id")), str(r.get("name")));
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : allRows) {
            if (!matchesCountry(r.get("country_code"), countryCode, false)) continue;
            if (levelNo != null && levelNo != toInt(r.get("level_no"), 0)) continue;
            if (!matches(r.get("code"), code) || !matches(r.get("name"), name) || !matchesExact(r.get("status"), status)) continue;
            Long parentId = toLong(r.get("parent_id"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("tenantId", r.get("tenant_id"));
            m.put("countryCode", str(r.get("country_code")));
            m.put("parentId", parentId);
            m.put("parentCode", str(r.get("parent_code")));
            m.put("parentName", parentId == null ? "" : idToName.getOrDefault(parentId, ""));
            m.put("code", str(r.get("code")));
            m.put("name", str(r.get("name")));
            m.put("nameEn", str(r.get("name_en")));
            m.put("levelNo", toInt(r.get("level_no"), 0));
            m.put("postalPrefix", str(r.get("postal_prefix")));
            m.put("sortOrder", toInt(r.get("sort_order"), 100));
            m.put("status", str(r.get("status")));
            m.put("sourceTemplateId", r.get("source_template_id"));
            m.put("isPreset", toBool(r.get("is_preset"), false));
            m.put("updatedAt", isoUtc(r.get("update_time")));
            out.add(m);
        }
        return out;
    }

    public List<Map<String, Object>> listCountries(TianshuModelingActor actor, String scope) {
        return listAdminRegions(actor, scope, null, 0, null, null, "ACTIVE");
    }

    public Map<String, Object> createAdminRegion(TianshuModelingActor actor, String scope, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        long orgId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentOrgId();
        long deptId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentDeptId();
        String createUserId = isPlatformScope(tid) ? "" : resolveCreateUserId(actor);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeContext.assertTargetWriteAllowed(orgId, deptId);
        }
        String code = upperCode(body, "code", "区划编码不能为空");
        String name = requireText(body, "name", "区划名称不能为空");
        Long parentId = toLong(body.get("parentId"));
        String countryCode = str(body.get("countryCode")).toUpperCase(Locale.ROOT);
        String parentCode = "";
        int levelNo = toInt(body.get("levelNo"), parentId == null ? 0 : 1);
        if (parentId != null) {
            List<Map<String, Object>> parents = jdbc.queryForList(
                    "SELECT id, code, country_code, level_no FROM ts_admin_region WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                    parentId, tid);
            if (parents.isEmpty()) throw TianshuModelingException.badRequest("上级行政区划不存在");
            Map<String, Object> p = parents.getFirst();
            parentCode = str(p.get("code"));
            if (countryCode.isEmpty()) countryCode = str(p.get("country_code"));
            levelNo = toInt(p.get("level_no"), 0) + 1;
        }
        if (countryCode.isEmpty()) countryCode = code;
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_admin_region WHERE tenant_id = ? AND code = ? AND deleted = FALSE",
                Integer.class, tid, code);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("行政区划编码已存在: " + code);
        long id = insertReturningId(
                "INSERT INTO ts_admin_region (tenant_id, country_code, parent_id, parent_code, code, name, name_en, level_no, postal_prefix, sort_order, status, is_preset, create_user, update_user, org_id, dept_id, create_user_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                tid, countryCode, parentId, parentCode, code, name, str(body.get("nameEn")), levelNo,
                str(body.get("postalPrefix")), toInt(body.get("sortOrder"), 100),
                strOrDefault(body.get("status"), "ACTIVE"), isPlatformScope(tid), actor.userId(), actor.userId(),
                orgId, deptId, createUserId);
        return Map.of("id", id, "code", code, "name", name, "levelNo", levelNo);
    }

    public Map<String, Object> updateAdminRegion(TianshuModelingActor actor, String scope, long id, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_admin_region", tid, id, "行政区划不存在");
        String code = upperCode(body, "code", "区划编码不能为空");
        String name = requireText(body, "name", "区划名称不能为空");
        Long parentId = toLong(body.get("parentId"));
        if (Objects.equals(parentId, id)) throw TianshuModelingException.badRequest("上级行政区划不能选择自身");
        String countryCode = str(body.get("countryCode")).toUpperCase(Locale.ROOT);
        String parentCode = "";
        int levelNo = toInt(body.get("levelNo"), parentId == null ? 0 : 1);
        if (parentId != null) {
            List<Map<String, Object>> parents = jdbc.queryForList(
                    "SELECT id, code, country_code, level_no FROM ts_admin_region WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                    parentId, tid);
            if (parents.isEmpty()) throw TianshuModelingException.badRequest("上级行政区划不存在");
            Map<String, Object> p = parents.getFirst();
            parentCode = str(p.get("code"));
            if (countryCode.isEmpty()) countryCode = str(p.get("country_code"));
            levelNo = toInt(p.get("level_no"), 0) + 1;
        }
        if (countryCode.isEmpty()) countryCode = code;
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_admin_region WHERE tenant_id = ? AND code = ? AND id <> ? AND deleted = FALSE",
                Integer.class, tid, code, id);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("行政区划编码已存在: " + code);
        int updated = jdbc.update(
                "UPDATE ts_admin_region SET country_code = ?, parent_id = ?, parent_code = ?, code = ?, name = ?, name_en = ?, level_no = ?, postal_prefix = ?, sort_order = ?, status = ?, update_user = ?, update_time = CURRENT_TIMESTAMP "
                        + "WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                countryCode, parentId, parentCode, code, name, str(body.get("nameEn")), levelNo,
                str(body.get("postalPrefix")), toInt(body.get("sortOrder"), 100),
                strOrDefault(body.get("status"), "ACTIVE"), actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("行政区划不存在");
        return Map.of("id", id, "code", code, "name", name);
    }

    public void deleteAdminRegion(TianshuModelingActor actor, String scope, long id) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_admin_region", tid, id, "行政区划不存在");
        Integer children = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_admin_region WHERE tenant_id = ? AND parent_id = ? AND deleted = FALSE",
                Integer.class, tid, id);
        if (children != null && children > 0) throw TianshuModelingException.conflict("该行政区划存在下级节点，无法删除");
        int updated = jdbc.update(
                "UPDATE ts_admin_region SET deleted = TRUE, update_user = ?, update_time = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("行政区划不存在");
    }

    // =========================================================================
    // 5. Tax ID Types
    // =========================================================================
    public List<Map<String, Object>> listTaxIdTypes(TianshuModelingActor actor, String scope, String countryCode, boolean includeGlobal,
                                                    String idCategory, String code, String name, String status) {
        long tid = resolveTargetTenantId(actor, scope);
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id, country_code, code, name, id_category, format_pattern, sample_value, description, sort_order, status, source_template_id, is_preset, update_time "
                        + "FROM ts_tax_id_type WHERE tenant_id = ? AND deleted = FALSE ");
        List<Object> params = new ArrayList<>();
        params.add(tid);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeSqlHelper.appendReadPredicate(sql, params, SqlColumns.standard(""));
        }
        sql.append("ORDER BY country_code, sort_order, id");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql.toString(), params.toArray())) {
            if (!matchesCountry(r.get("country_code"), countryCode, includeGlobal)) continue;
            if (!matchesExact(r.get("id_category"), idCategory)
                    || !matches(r.get("code"), code)
                    || !matches(r.get("name"), name)
                    || !matchesExact(r.get("status"), status)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("tenantId", r.get("tenant_id"));
            m.put("countryCode", str(r.get("country_code")));
            m.put("code", str(r.get("code")));
            m.put("name", str(r.get("name")));
            m.put("idCategory", str(r.get("id_category")));
            m.put("formatPattern", str(r.get("format_pattern")));
            m.put("sampleValue", str(r.get("sample_value")));
            m.put("description", str(r.get("description")));
            m.put("sortOrder", toInt(r.get("sort_order"), 100));
            m.put("status", str(r.get("status")));
            m.put("sourceTemplateId", r.get("source_template_id"));
            m.put("isPreset", toBool(r.get("is_preset"), false));
            m.put("updatedAt", isoUtc(r.get("update_time")));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> createTaxIdType(TianshuModelingActor actor, String scope, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        long orgId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentOrgId();
        long deptId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentDeptId();
        String createUserId = isPlatformScope(tid) ? "" : resolveCreateUserId(actor);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeContext.assertTargetWriteAllowed(orgId, deptId);
        }
        String countryCode = upperCode(body, "countryCode", "适用国家/地区不能为空");
        String code = upperCode(body, "code", "标识编码不能为空");
        String name = requireText(body, "name", "标识名称不能为空");
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_tax_id_type WHERE tenant_id = ? AND country_code = ? AND code = ? AND deleted = FALSE",
                Integer.class, tid, countryCode, code);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("该国家/地区下标识编码已存在: " + code);
        long id = insertReturningId(
                "INSERT INTO ts_tax_id_type (tenant_id, country_code, code, name, id_category, format_pattern, sample_value, description, sort_order, status, is_preset, create_user, update_user, org_id, dept_id, create_user_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                tid, countryCode, code, name, strOrDefault(body.get("idCategory"), "BOTH").toUpperCase(Locale.ROOT),
                str(body.get("formatPattern")), str(body.get("sampleValue")), str(body.get("description")),
                toInt(body.get("sortOrder"), 100), strOrDefault(body.get("status"), "ACTIVE"),
                isPlatformScope(tid), actor.userId(), actor.userId(), orgId, deptId, createUserId);
        return Map.of("id", id, "code", code, "name", name);
    }

    public Map<String, Object> updateTaxIdType(TianshuModelingActor actor, String scope, long id, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_tax_id_type", tid, id, "注册与纳税标识类型不存在");
        String countryCode = upperCode(body, "countryCode", "适用国家/地区不能为空");
        String code = upperCode(body, "code", "标识编码不能为空");
        String name = requireText(body, "name", "标识名称不能为空");
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_tax_id_type WHERE tenant_id = ? AND country_code = ? AND code = ? AND id <> ? AND deleted = FALSE",
                Integer.class, tid, countryCode, code, id);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("该国家/地区下标识编码已存在: " + code);
        int updated = jdbc.update(
                "UPDATE ts_tax_id_type SET country_code = ?, code = ?, name = ?, id_category = ?, format_pattern = ?, sample_value = ?, description = ?, sort_order = ?, status = ?, update_user = ?, update_time = CURRENT_TIMESTAMP "
                        + "WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                countryCode, code, name, strOrDefault(body.get("idCategory"), "BOTH").toUpperCase(Locale.ROOT),
                str(body.get("formatPattern")), str(body.get("sampleValue")), str(body.get("description")),
                toInt(body.get("sortOrder"), 100), strOrDefault(body.get("status"), "ACTIVE"),
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("注册与纳税标识类型不存在");
        return Map.of("id", id, "code", code, "name", name);
    }

    public void deleteTaxIdType(TianshuModelingActor actor, String scope, long id) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_tax_id_type", tid, id, "注册与纳税标识类型不存在");
        int updated = jdbc.update(
                "UPDATE ts_tax_id_type SET deleted = TRUE, update_user = ?, update_time = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("注册与纳税标识类型不存在");
    }

    // =========================================================================
    // 6. Industries
    // =========================================================================
    public List<Map<String, Object>> listIndustries(TianshuModelingActor actor, String scope, String countryCode, boolean includeGlobal,
                                                    String standardName, Integer levelNo, String code, String name, String status) {
        long tid = resolveTargetTenantId(actor, scope);
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id, country_code, standard_name, parent_id, parent_code, code, name, name_en, level_no, sort_order, status, source_template_id, is_preset, update_time "
                        + "FROM ts_industry WHERE tenant_id = ? AND deleted = FALSE ");
        List<Object> params = new ArrayList<>();
        params.add(tid);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeSqlHelper.appendReadPredicate(sql, params, SqlColumns.standard(""));
        }
        sql.append("ORDER BY country_code, sort_order, id");
        List<Map<String, Object>> allRows = jdbc.queryForList(sql.toString(), params.toArray());
        Map<Long, String> idToName = new HashMap<>();
        for (Map<String, Object> r : allRows) {
            idToName.put(toLong(r.get("id")), str(r.get("name")));
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : allRows) {
            if (!matchesCountry(r.get("country_code"), countryCode, includeGlobal)) continue;
            if (!matches(r.get("standard_name"), standardName)) continue;
            if (levelNo != null && levelNo != toInt(r.get("level_no"), 1)) continue;
            if (!matches(r.get("code"), code) || !matches(r.get("name"), name) || !matchesExact(r.get("status"), status)) continue;
            Long parentId = toLong(r.get("parent_id"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("tenantId", r.get("tenant_id"));
            m.put("countryCode", str(r.get("country_code")));
            m.put("standardName", str(r.get("standard_name")));
            m.put("parentId", parentId);
            m.put("parentCode", str(r.get("parent_code")));
            m.put("parentName", parentId == null ? "" : idToName.getOrDefault(parentId, ""));
            m.put("code", str(r.get("code")));
            m.put("name", str(r.get("name")));
            m.put("nameEn", str(r.get("name_en")));
            m.put("levelNo", toInt(r.get("level_no"), 1));
            m.put("sortOrder", toInt(r.get("sort_order"), 100));
            m.put("status", str(r.get("status")));
            m.put("sourceTemplateId", r.get("source_template_id"));
            m.put("isPreset", toBool(r.get("is_preset"), false));
            m.put("updatedAt", isoUtc(r.get("update_time")));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> createIndustry(TianshuModelingActor actor, String scope, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        long orgId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentOrgId();
        long deptId = isPlatformScope(tid) ? 0L : TianquanDataScopeContext.currentDeptId();
        String createUserId = isPlatformScope(tid) ? "" : resolveCreateUserId(actor);
        if (!isPlatformScope(tid)) {
            TianquanDataScopeContext.assertTargetWriteAllowed(orgId, deptId);
        }
        String code = upperCode(body, "code", "行业编码不能为空");
        String name = requireText(body, "name", "行业名称不能为空");
        Long parentId = toLong(body.get("parentId"));
        String countryCode = str(body.get("countryCode")).toUpperCase(Locale.ROOT);
        String standardName = str(body.get("standardName"));
        String parentCode = "";
        int levelNo = toInt(body.get("levelNo"), parentId == null ? 1 : 2);
        if (parentId != null) {
            List<Map<String, Object>> parents = jdbc.queryForList(
                    "SELECT id, code, country_code, standard_name, level_no FROM ts_industry WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                    parentId, tid);
            if (parents.isEmpty()) throw TianshuModelingException.badRequest("上级行业不存在");
            Map<String, Object> p = parents.getFirst();
            parentCode = str(p.get("code"));
            if (countryCode.isEmpty()) countryCode = str(p.get("country_code"));
            if (standardName.isEmpty()) standardName = str(p.get("standard_name"));
            levelNo = toInt(p.get("level_no"), 1) + 1;
        }
        if (countryCode.isEmpty()) countryCode = "GLOBAL";
        if (standardName.isEmpty()) standardName = "ISIC Rev.4";
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_industry WHERE tenant_id = ? AND code = ? AND deleted = FALSE",
                Integer.class, tid, code);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("行业编码已存在: " + code);
        long id = insertReturningId(
                "INSERT INTO ts_industry (tenant_id, country_code, standard_name, parent_id, parent_code, code, name, name_en, level_no, sort_order, status, is_preset, create_user, update_user, org_id, dept_id, create_user_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                tid, countryCode, standardName, parentId, parentCode, code, name, str(body.get("nameEn")), levelNo,
                toInt(body.get("sortOrder"), 100), strOrDefault(body.get("status"), "ACTIVE"),
                isPlatformScope(tid), actor.userId(), actor.userId(), orgId, deptId, createUserId);
        return Map.of("id", id, "code", code, "name", name);
    }

    public Map<String, Object> updateIndustry(TianshuModelingActor actor, String scope, long id, Map<String, Object> body) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_industry", tid, id, "行业分类不存在");
        String code = upperCode(body, "code", "行业编码不能为空");
        String name = requireText(body, "name", "行业名称不能为空");
        Long parentId = toLong(body.get("parentId"));
        if (Objects.equals(parentId, id)) throw TianshuModelingException.badRequest("上级行业不能选择自身");
        String countryCode = str(body.get("countryCode")).toUpperCase(Locale.ROOT);
        String standardName = str(body.get("standardName"));
        String parentCode = "";
        int levelNo = toInt(body.get("levelNo"), parentId == null ? 1 : 2);
        if (parentId != null) {
            List<Map<String, Object>> parents = jdbc.queryForList(
                    "SELECT id, code, country_code, standard_name, level_no FROM ts_industry WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                    parentId, tid);
            if (parents.isEmpty()) throw TianshuModelingException.badRequest("上级行业不存在");
            Map<String, Object> p = parents.getFirst();
            parentCode = str(p.get("code"));
            if (countryCode.isEmpty()) countryCode = str(p.get("country_code"));
            if (standardName.isEmpty()) standardName = str(p.get("standard_name"));
            levelNo = toInt(p.get("level_no"), 1) + 1;
        }
        if (countryCode.isEmpty()) countryCode = "GLOBAL";
        if (standardName.isEmpty()) standardName = "ISIC Rev.4";
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_industry WHERE tenant_id = ? AND code = ? AND id <> ? AND deleted = FALSE",
                Integer.class, tid, code, id);
        if (dup != null && dup > 0) throw TianshuModelingException.conflict("行业编码已存在: " + code);
        int updated = jdbc.update(
                "UPDATE ts_industry SET country_code = ?, standard_name = ?, parent_id = ?, parent_code = ?, code = ?, name = ?, name_en = ?, level_no = ?, sort_order = ?, status = ?, update_user = ?, update_time = CURRENT_TIMESTAMP "
                        + "WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                countryCode, standardName, parentId, parentCode, code, name, str(body.get("nameEn")), levelNo,
                toInt(body.get("sortOrder"), 100), strOrDefault(body.get("status"), "ACTIVE"),
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("行业分类不存在");
        return Map.of("id", id, "code", code, "name", name);
    }

    public void deleteIndustry(TianshuModelingActor actor, String scope, long id) {
        long tid = resolveTargetTenantId(actor, scope);
        assertRowWriteAllowed("ts_industry", tid, id, "行业分类不存在");
        Integer children = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ts_industry WHERE tenant_id = ? AND parent_id = ? AND deleted = FALSE",
                Integer.class, tid, id);
        if (children != null && children > 0) throw TianshuModelingException.conflict("该行业分类存在下级节点，无法删除");
        int updated = jdbc.update(
                "UPDATE ts_industry SET deleted = TRUE, update_user = ?, update_time = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ? AND deleted = FALSE",
                actor.userId(), id, tid);
        if (updated == 0) throw TianshuModelingException.notFound("行业分类不存在");
    }

    // =========================================================================
    // Helpers
    // =========================================================================
    private long insertReturningId(String sql, Object... args) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, kh);
        Map<String, Object> keys = kh.getKeys();
        if (keys != null && keys.get("id") instanceof Number n) return n.longValue();
        Number key = kh.getKey();
        return key != null ? key.longValue() : 0L;
    }

    private static boolean matches(Object value, String filter) {
        if (filter == null || filter.isBlank()) return true;
        return str(value).toLowerCase(Locale.ROOT).contains(filter.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean matchesExact(Object value, String filter) {
        if (filter == null || filter.isBlank()) return true;
        return str(value).equalsIgnoreCase(filter.trim());
    }

    private static boolean matchesCountry(Object value, String countryCode, boolean includeGlobal) {
        if (countryCode == null || countryCode.isBlank()) return true;
        String v = str(value).toUpperCase(Locale.ROOT);
        String filter = countryCode.trim().toUpperCase(Locale.ROOT);
        if (v.equals(filter)) return true;
        return includeGlobal && "GLOBAL".equals(v);
    }

    private static String requireText(Map<String, Object> body, String key, String err) {
        String val = str(body.get(key));
        if (val.isBlank()) throw TianshuModelingException.badRequest(err);
        return val;
    }

    private static String upperCode(Map<String, Object> body, String key, String err) {
        return requireText(body, key, err).toUpperCase(Locale.ROOT);
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }
    private static String strOrDefault(Object o, String def) { String s = str(o); return s.isBlank() ? def : s; }

    private static Long toLong(Object o) {
        if (o instanceof Number n) return n.longValue();
        if (o instanceof String s && !s.isBlank()) return Long.parseLong(s.trim());
        return null;
    }

    private static boolean toBool(Object o, boolean def) {
        if (o == null) return def;
        if (o instanceof Boolean b) return b;
        if (o instanceof Number n) return n.intValue() != 0;
        String s = String.valueOf(o).trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return def;
        return "true".equals(s) || "1".equals(s) || "yes".equals(s);
    }

    private static int toInt(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        if (o instanceof String s && !s.isBlank()) {
            try { return Integer.parseInt(s.trim()); }
            catch (NumberFormatException ex) { throw TianshuModelingException.badRequest("整数格式无效: " + s); }
        }
        return def;
    }

    private static BigDecimal toDecimal(Object o, String err) {
        if (o == null) throw TianshuModelingException.badRequest(err);
        try {
            if (o instanceof BigDecimal bd) return bd;
            if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
            String s = String.valueOf(o).trim();
            if (s.isEmpty()) throw TianshuModelingException.badRequest(err);
            return new BigDecimal(s);
        } catch (NumberFormatException ex) {
            throw TianshuModelingException.badRequest(err);
        }
    }

    private static String isoUtc(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp ts) return ts.toInstant().toString();
        if (o instanceof Instant inst) return inst.toString();
        if (o instanceof OffsetDateTime odt) return odt.toInstant().toString();
        if (o instanceof ZonedDateTime zdt) return zdt.toInstant().toString();
        if (o instanceof Date d) return d.toInstant().toString();
        return String.valueOf(o);
    }
}
