package com.snail.platform.framework.data.observability;

import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry.PoolMetrics;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * 模块级数据源健康检查。仅输出模块状态，不把连接串、账号、密码或驱动异常消息写入健康详情。
 * 同一部署模式下的同名连接池只探测一次，结果仍按模块分别输出。
 */
public final class SnailDataSourceHealthIndicator implements HealthIndicator {

    /** 仅记录模块标识的告警日志。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(SnailDataSourceHealthIndicator.class);
    /** 借出连接后的有效性校验超时时间，单位为秒。 */
    private static final int VALIDATION_TIMEOUT_SECONDS = 2;

    /** 提供各模块数据访问入口及健康探测去重所需的连接池快照。 */
    private final ModuleDataSourceRegistry dataSources;

    /**
     * 创建数据源健康检查器。
     *
     * @param dataSources 模块数据源注册表
     */
    public SnailDataSourceHealthIndicator(ModuleDataSourceRegistry dataSources) {
        this.dataSources = dataSources;
    }

    /**
     * 探测全部模块并汇总健康状态：全部通过为 UP，任一失败为 DOWN 且附带 failedModules。
     * 共享连接池的模块复用探测结果，但每个模块仍各自输出状态。
     */
    @Override
    public Health health() {
        Map<String, String> moduleStates = new LinkedHashMap<>();
        List<String> failedModules = new ArrayList<>();
        Map<String, Boolean> checkedPools = new LinkedHashMap<>();
        for (Map.Entry<String, ModuleDataAccess> entry : dataSources.modules().entrySet()) {
            String moduleId = entry.getKey();
            // 能识别连接池时按“部署模式 + 池名”去重，无快照的模块各自探测。
            String poolKey = dataSources.poolMetricsFor(moduleId)
                    .map(SnailDataSourceHealthIndicator::poolKey)
                    .orElse("module:" + moduleId);
            // 共享同一连接池的模块只实际探测一次，其余模块复用结果。
            boolean healthy = checkedPools.computeIfAbsent(poolKey, ignored -> probe(moduleId, entry.getValue()));
            // 将探测结果映射为模块状态，并单独汇总失败模块。
            moduleStates.put(moduleId, healthy ? "UP" : "DOWN");
            if (!healthy) {
                failedModules.add(moduleId);
            }
        }
        return failedModules.isEmpty()
                ? Health.up().withDetail("modules", moduleStates).build()
                : Health.down()
                        .withDetail("modules", moduleStates)
                        .withDetail("failedModules", failedModules)
                        .build();
    }

    /**
     * 生成健康探测的连接池去重键。
     *
     * @param snapshot 连接池指标快照
     * @return 部署模式与池名组成的去重键
     */
    private static String poolKey(PoolMetrics snapshot) {
        return snapshot.mode() + ":" + snapshot.poolName();
    }

    /**
     * 借出连接并校验其有效性；连接无效或探测异常均视为不健康，且只记录模块标识。
     *
     * @param moduleId 模块标识
     * @param access 模块数据访问入口
     * @return 连接有效返回 {@code true}，否则返回 {@code false}
     */
    private static boolean probe(String moduleId, ModuleDataAccess access) {
        // try-with-resources 确保探测用完即归还连接。
        try (Connection connection = access.dataSource().getConnection()) {
            // 借出成功后还需在超时时间内通过 JDBC 有效性校验。
            if (connection.isValid(VALIDATION_TIMEOUT_SECONDS)) {
                return true;
            }
            LOGGER.warn("Snail data health check is DOWN for module {}", moduleId);
            return false;
        } catch (Exception failure) {
            // 异常可能包含连接串或凭据，日志只记录模块标识。
            LOGGER.warn("Snail data health check failed for module {}", moduleId);
            return false;
        }
    }
}
