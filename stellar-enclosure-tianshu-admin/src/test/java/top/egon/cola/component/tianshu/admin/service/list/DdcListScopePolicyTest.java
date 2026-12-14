package top.egon.cola.component.tianshu.admin.service.list;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import top.egon.cola.component.tianshu.api.list.ListDefinitionBinding;
import top.egon.cola.platform.tianquan.jianshen.starter.autoconfigure.Rbac3StarterProperties;

import static org.assertj.core.api.Assertions.assertThat;

class DdcListScopePolicyTest {
    @Test void deployedDefaultScopeMappingMatchesTheActivatedListDeclaration() throws Exception {
        var environment = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
                .forEach(environment.getPropertySources()::addLast);
        var policy = Binder.get(environment).bind("egon.cola.platform.tianquan.jianshen.user-scope-policy",
                Bindable.of(Rbac3StarterProperties.UserScopePolicyProperties.class)).orElseThrow(IllegalStateException::new);
        assertThat(ListDefinitionBinding.scopePolicyDigest(policy.isEnabled(), policy.getPermissionScopes()))
                .isEqualTo("684f0f28409ad1f5a237fa0dd2cc68cc242838f351735db98d0daf74aee02307");
    }
}
