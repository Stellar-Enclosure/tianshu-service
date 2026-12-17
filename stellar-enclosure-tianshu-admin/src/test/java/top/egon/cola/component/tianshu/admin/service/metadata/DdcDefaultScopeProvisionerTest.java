package top.egon.cola.component.tianshu.admin.service.metadata;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import top.egon.cola.component.tianshu.admin.model.bo.DdcAppBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcBizBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcEnvBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceBO;
import top.egon.cola.component.tianshu.admin.model.bo.DdcNamespaceEnvAppBindingBO;
import top.egon.cola.component.tianshu.admin.repository.DdcAppRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcBizRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcEnvRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceEnvAppBindingRepository;
import top.egon.cola.component.tianshu.admin.repository.DdcNamespaceRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DdcDefaultScopeProvisionerTest {

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> providerOf(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(bean);
        return provider;
    }

    @Test
    void seedsZiweiAndTianshiDomainsNineAppsFourEnvsAndDefaultBindings() {
        DdcBizRepository bizRepo = mock(DdcBizRepository.class);
        DdcEnvRepository envRepo = mock(DdcEnvRepository.class);
        DdcNamespaceRepository nsRepo = mock(DdcNamespaceRepository.class);
        DdcAppRepository appRepo = mock(DdcAppRepository.class);
        DdcNamespaceEnvAppBindingRepository bindingRepo = mock(DdcNamespaceEnvAppBindingRepository.class);
        DdcScopeGate scopeGate = mock(DdcScopeGate.class);

        List<DdcBizBO> bizs = new ArrayList<>();
        List<DdcEnvBO> envs = new ArrayList<>();
        List<DdcNamespaceBO> namespaces = new ArrayList<>();
        List<DdcAppBO> apps = new ArrayList<>();
        List<DdcNamespaceEnvAppBindingBO> bindings = new ArrayList<>();

        when(bizRepo.findByBizCode(anyString())).thenAnswer(inv -> {
            String code = inv.getArgument(0);
            return bizs.stream().filter(b -> code.equals(b.getBizCode())).findFirst();
        });
        when(bizRepo.insert(any(DdcBizBO.class))).thenAnswer(inv -> {
            DdcBizBO b = inv.getArgument(0);
            b.setId((long) (bizs.size() + 1));
            bizs.add(b);
            return b;
        });
        when(bizRepo.list(any(), any())).thenAnswer(inv -> List.copyOf(bizs));

        when(envRepo.findByEnvCode(anyString())).thenAnswer(inv -> {
            String code = inv.getArgument(0);
            return envs.stream().filter(e -> code.equals(e.getEnvCode())).findFirst();
        });
        when(envRepo.insert(any(DdcEnvBO.class))).thenAnswer(inv -> {
            DdcEnvBO e = inv.getArgument(0);
            e.setId((long) (envs.size() + 1));
            envs.add(e);
            return e;
        });
        when(envRepo.findAllByOrderBySortOrderAsc()).thenAnswer(inv -> List.copyOf(envs));

        when(appRepo.findByBizCodeAndAppCode(anyString(), anyString())).thenAnswer(inv -> {
            String biz = inv.getArgument(0);
            String app = inv.getArgument(1);
            return apps.stream().filter(a -> biz.equals(a.getBizCode()) && app.equals(a.getAppCode())).findFirst();
        });
        when(appRepo.existsByAppCode(anyString())).thenAnswer(inv -> {
            String app = inv.getArgument(0);
            return apps.stream().anyMatch(a -> app.equals(a.getAppCode()));
        });
        when(appRepo.insert(any(DdcAppBO.class))).thenAnswer(inv -> {
            DdcAppBO a = inv.getArgument(0);
            a.setId((long) (apps.size() + 10));
            apps.add(a);
            return a;
        });
        when(appRepo.findByBizCode(anyString())).thenAnswer(inv -> {
            String biz = inv.getArgument(0);
            return apps.stream().filter(a -> biz.equals(a.getBizCode())).toList();
        });

        when(nsRepo.findByBizCodeAndNamespaceCode(anyString(), anyString())).thenAnswer(inv -> {
            String biz = inv.getArgument(0);
            String ns = inv.getArgument(1);
            return namespaces.stream()
                    .filter(n -> biz.equals(n.getBizCode()) && ns.equals(n.getNamespaceCode()))
                    .findFirst();
        });
        when(nsRepo.insert(any(DdcNamespaceBO.class))).thenAnswer(inv -> {
            DdcNamespaceBO n = inv.getArgument(0);
            n.setId((long) (namespaces.size() + 100));
            namespaces.add(n);
            return n;
        });

        when(bindingRepo.existsByNamespaceIdAndEnvCodeAndAppId(anyLong(), anyString(), anyLong())).thenAnswer(inv -> {
            Long nsId = inv.getArgument(0);
            String env = inv.getArgument(1);
            Long appId = inv.getArgument(2);
            return bindings.stream().anyMatch(b ->
                    nsId.equals(b.getNamespaceId()) && env.equals(b.getEnvCode()) && appId.equals(b.getAppId()));
        });
        when(bindingRepo.insert(any(DdcNamespaceEnvAppBindingBO.class))).thenAnswer(inv -> {
            DdcNamespaceEnvAppBindingBO b = inv.getArgument(0);
            b.setId((long) (bindings.size() + 1000));
            bindings.add(b);
            return b;
        });

        DdcDefaultScopeProvisioner provisioner = new DdcDefaultScopeProvisioner(
                providerOf(null),
                providerOf(null),
                providerOf(null),
                providerOf(bizRepo),
                providerOf(envRepo),
                providerOf(nsRepo),
                providerOf(appRepo),
                providerOf(bindingRepo),
                providerOf(scopeGate)
        );

        provisioner.ensureCurrentTenantCatalogSeeded(1L);

        assertThat(bizs).extracting(DdcBizBO::getBizCode).containsExactly("ziwei", "tianshi");
        assertThat(envs).extracting(DdcEnvBO::getEnvCode).containsExactly("dev", "test", "staging", "prod");
        assertThat(apps).extracting(DdcAppBO::getAppCode).containsExactlyInAnyOrder(
                "tianquan", "tianshu", "yuheng", "yaoguang", "tianji", "tianxuan",
                "zongren", "bodu", "liesi"
        );
        assertThat(namespaces).hasSize(2);
        assertThat(bindings).hasSize(9 * 4);
    }
}
