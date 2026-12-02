package top.egon.cola.component.tianshu.admin.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(value = "ddcTenantIngressRoutePublicationConfiguration", proxyBeanMethods = false)
@ConditionalOnProperty(name = DdcTenantIngressProperties.ON, havingValue = "true")
public class DdcTenantIngressRoutePublicationConfiguration {
    @Bean("ddcTenantIngressRouteReadTransaction")
    TransactionTemplate routeRead(@Qualifier("transactionManager") PlatformTransactionManager manager) {
        var transaction = shortTransaction(manager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        transaction.setReadOnly(true);
        return transaction;
    }

    @Bean("ddcTenantIngressRouteWriteTransaction")
    TransactionTemplate routeWrite(@Qualifier("transactionManager") PlatformTransactionManager manager) {
        return shortTransaction(manager);
    }

    private static TransactionTemplate shortTransaction(PlatformTransactionManager manager) {
        var transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setTimeout(3);
        return transaction;
    }
}
