package top.egon.cola.component.tianshu.admin.service.i18n;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import top.egon.cola.component.common.core.exception.CommonException;
import top.egon.cola.component.tianshu.admin.config.DdcAdminUiI18nProperties;
import top.egon.cola.component.tianshu.admin.model.vo.DdcAdminUiI18nBootstrap;
import top.egon.cola.component.tianshu.admin.model.vo.DdcAdminUiI18nInitializeResult;
import top.egon.cola.component.tianshu.admin.model.vo.DdcI18nBundleResult;
import top.egon.cola.component.tianshu.admin.repository.DdcI18nPageRepository;
import top.egon.cola.component.tianshu.admin.security.management.DdcAdminCapability;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Service("ddcAdminUiI18nService")
@RequiredArgsConstructor
public class DdcAdminUiI18nService {
    private final DdcAdminUiI18nProperties properties;
    @Qualifier("ddcAdminUiI18nCatalog") private final DdcAdminUiI18nCatalog catalog;
    @Qualifier("ddcI18nPageRepository") private final DdcI18nPageRepository repository;
    @Qualifier("ddcI18nScopeValidator") private final DdcI18nScopeValidator scopes;
    @Qualifier("ddcI18nValidation") private final DdcI18nValidation validation;
    @Qualifier("ddcI18nPageService") private final DdcI18nPageService pages;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DdcAdminUiI18nBootstrap bootstrap() {
        var scope = properties.scope();
        boolean available = scopes.availableForAdminBootstrap(scope);
        var declaredPages = catalog.pages();
        var published = available
                ? repository.findPublishedTranslations(scope, declaredPages.stream().map(DdcAdminUiI18nCatalog.Page::pageCode).toList())
                : Map.<String, String>of();
        LinkedHashSet<String> locales = new LinkedHashSet<>(List.of(DdcAdminUiI18nCatalog.DEFAULT_LOCALE, "en-US"));
        for (var page : declaredPages) {
            locales.addAll(page.translations().keySet());
            String translations = published.get(page.pageCode());
            if (translations != null) locales.addAll(validation.read(translations).keySet());
        }
        return new DdcAdminUiI18nBootstrap(scope, DdcAdminUiI18nCatalog.DEFAULT_LOCALE, List.copyOf(locales),
                declaredPages.stream().map(page -> new DdcAdminUiI18nBootstrap.Page(page.pageCode(), page.name())).toList(),
                false);
    }

    public DdcI18nBundleResult bundle(String pageCode, String locale) {
        throw DdcI18nValidation.invalid("An explicit catalog scope and activation version are required");
    }

    public DdcI18nBundleResult bundle(String catalogScopeId, String activationVersion, String pageCode, String locale) {
        try {
            return pages.adminBundle(properties.scope(), catalogScopeId, activationVersion, pageCode, locale);
        } catch (CommonException failure) {
            if (failure.getCode() != 56431 && failure.getCode() != 56432 && failure.getCode() != 56042) {
                throw failure;
            }
            scopes.requirePermission(DdcAdminCapability.READ);
            validation.key(pageCode);
            validation.locale(locale);
            var scope = properties.scope();
            Map<String, String> messages = catalog.pages().stream().anyMatch(p -> p.pageCode().equals(pageCode))
                    ? catalog.messages(pageCode, locale, true)
                    : catalog.messages("common", locale, false);
            var catalogScope = new top.egon.cola.platform.tianquan.jianshen.contract.permission.CatalogScope(
                    catalogScopeId,
                    top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider.currentTenantId().toString(),
                    scope.bizCode(), scope.appCode(), scope.namespaceCode(), scope.env());
            String version = DdcAdminUiI18nCatalog.digest(catalogScopeId + ":" + activationVersion + ":" + pageCode + ":" + locale);
            return new DdcI18nBundleResult(pageCode, locale, DdcAdminUiI18nCatalog.DEFAULT_LOCALE, version,
                    java.util.Collections.unmodifiableMap(messages), catalogScope, activationVersion,
                    Map.of(), Map.of(), List.of());
        }
    }

    public DdcAdminUiI18nInitializeResult initialize() {
        scopes.requirePermission(DdcAdminCapability.READ);
        throw new CommonException(56433, "TIANSHU_I18N_MANIFEST_REQUIRED", "Console defaults must be imported and activated through the standard producer manifest");
    }

}
