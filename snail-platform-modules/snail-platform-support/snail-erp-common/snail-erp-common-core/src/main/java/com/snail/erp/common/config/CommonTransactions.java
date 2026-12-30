package com.snail.erp.common.config;

import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 在 common 模块逻辑数据源上开启读写事务；不混用其他模块数据源或全局事务管理器。
 */
@Component
public class CommonTransactions {

    /** common 模块读写事务模板。 */
    private final TransactionTemplate transactionTemplate;
    /** common 模块只读事务模板。 */
    private final TransactionTemplate readOnlyTemplate;

    /**
     * 绑定 common 逻辑数据源事务管理器。
     *
     * @param dataSources 模块数据源注册表
     */
    public CommonTransactions(ModuleDataSourceRegistry dataSources) {
        var transactionManager = dataSources.require(CommonModule.MODULE_ID).transactionManager();
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTemplate.setReadOnly(true);
    }

    /**
     * 在读写事务中执行动作，运行时异常整体回滚。
     *
     * @param action 业务动作
     * @param <T> 返回类型
     * @return 动作结果
     */
    public <T> T execute(Supplier<T> action) {
        return transactionTemplate.execute(status -> action.get());
    }

    /**
     * 在只读事务中执行多表读取。
     *
     * @param action 读取动作
     * @param <T> 返回类型
     * @return 动作结果
     */
    public <T> T read(Supplier<T> action) {
        return readOnlyTemplate.execute(status -> action.get());
    }
}
