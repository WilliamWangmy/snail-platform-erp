package com.snail.erp.approval.infrastructure.flowable;

import com.snail.erp.approval.application.ApprovalModule;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import java.util.Map;
import org.flowable.engine.ProcessEngine;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Flowable 引擎延迟持有者。模块数据表由平台 Flyway Runner 在容器刷新后迁移，
 * 因此引擎必须在首次业务调用时构建，不能在容器启动阶段查询引擎表。
 */
@Component
public class ApprovalEngineHolder implements DisposableBean {

    private final ModuleDataSourceRegistry moduleDataSourceRegistry;
    private final ApprovalServiceTaskBridge serviceTaskBridge;
    private final Environment environment;
    private volatile ProcessEngine engine;

    public ApprovalEngineHolder(ModuleDataSourceRegistry moduleDataSourceRegistry,
                                ApprovalServiceTaskBridge serviceTaskBridge, Environment environment) {
        this.moduleDataSourceRegistry = moduleDataSourceRegistry;
        this.serviceTaskBridge = serviceTaskBridge;
        this.environment = environment;
    }

    /** 获取或延迟创建 Flowable 8 引擎。 */
    public ProcessEngine engine() {
        ProcessEngine current = engine;
        if (current == null) {
            synchronized (this) {
                current = engine;
                if (current == null) {
                    current = build();
                    engine = current;
                }
            }
        }
        return current;
    }

    private ProcessEngine build() {
        ModuleDataAccess access = moduleDataSourceRegistry.require(ApprovalModule.MODULE_ID);
        SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
        configuration.setEngineName("snail-erp-approval");
        configuration.setDataSource(access.dataSource());
        configuration.setTransactionManager(access.transactionManager());
        configuration.setDatabaseSchemaUpdate("false");
        configuration.setHistory("audit");
        configuration.setDisableIdmEngine(true);
        configuration.setAsyncExecutorActivate(environment.getProperty(
                "snail.approval.async-executor-enabled", Boolean.class, true));
        configuration.setAsyncHistoryEnabled(false);
        configuration.setEnableSafeBpmnXml(true);
        configuration.setBeans(Map.of("approvalServiceTask", serviceTaskBridge));
        return configuration.buildProcessEngine();
    }

    @Override
    public void destroy() {
        ProcessEngine current = engine;
        if (current != null) {
            current.close();
        }
    }
}
