package com.snail.platform.framework.data.migration;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;

/**
 * 应用启动时触发各模块 Flyway 迁移，并在业务应用运行器之前完成。
 */
public final class FlywayMigrationRunner implements ApplicationRunner, Ordered {

    /** 记录各模块迁移结果摘要的日志器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(FlywayMigrationRunner.class);
    /** 提供按模块迁移并返回结果摘要的注册器。 */
    private final FlywayMigrationRegistrar registrar;

    /**
     * 创建启动迁移执行器。
     *
     * @param registrar 按模块迁移的注册器
     * @throws IllegalArgumentException {@code registrar} 为 {@code null} 时
     */
    public FlywayMigrationRunner(FlywayMigrationRegistrar registrar) {
        if (registrar == null) {
            throw new IllegalArgumentException("registrar must not be null");
        }
        this.registrar = registrar;
    }

    /**
     * 执行全部模块迁移并逐条记录摘要；迁移失败时异常直接向上传播，阻止后续启动步骤。
     *
     * @param args 应用启动参数，本执行器不使用
     * @throws RuntimeException 注册器执行迁移失败时抛出
     */
    @Override
    public void run(ApplicationArguments args) {
        // 任一模块迁移失败都会在此抛出，后续日志不会执行。
        List<MigrationResult> results = registrar.migrate();
        for (MigrationResult result : results) {
            // 仅输出模块标识、Schema、脚本数与耗时，不输出连接串或凭据。
            LOGGER.info(
                    "snail-data migration complete: moduleId={}, schemas={}, migrationsExecuted={}, durationMillis={}",
                    result.moduleId(),
                    result.schemas(),
                    result.migrationsExecuted(),
                    result.durationMillis());
        }
    }

    /**
     * 返回最高优先级，确保模块迁移早于业务应用运行器启动。
     *
     * @return {@link Ordered#HIGHEST_PRECEDENCE}
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
