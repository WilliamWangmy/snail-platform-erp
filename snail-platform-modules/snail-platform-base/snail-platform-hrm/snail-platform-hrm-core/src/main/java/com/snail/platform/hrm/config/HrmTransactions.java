package com.snail.platform.hrm.config;

import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 在 HRM 模块逻辑数据源上开启读写事务；不混用其他模块数据源或全局事务管理器。
 */
@Component
public class HrmTransactions {

    /** HRM 模块读写事务模板。 */
    private final TransactionTemplate transactionTemplate;
    /** HRM 模块只读事务模板。 */
    private final TransactionTemplate readOnlyTemplate;

    /**
     * 绑定 HRM 模块事务管理器构建读写与只读事务模板。
     *
     * @param dataSources 模块数据源注册表
     */
    public HrmTransactions(ModuleDataSourceRegistry dataSources) {
        var transactionManager = dataSources.require(HrmModule.MODULE_ID).transactionManager();
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTemplate.setReadOnly(true);
    }

    /**
     * 在 HRM 模块读写事务中执行操作；动作抛出运行时异常时整体回滚。
     *
     * @param action 事务内业务动作
     * @param <T> 返回类型
     * @return 动作结果
     */
    public <T> T execute(Supplier<T> action) {
        return transactionTemplate.execute(status -> action.get());
    }

    /**
     * 在 HRM 模块只读事务中执行多表读取与批量装配，保证同一快照内完成。
     *
     * @param action 只读查询动作
     * @param <T> 返回类型
     * @return 查询结果
     */
    public <T> T read(Supplier<T> action) {
        return readOnlyTemplate.execute(status -> action.get());
    }
}
