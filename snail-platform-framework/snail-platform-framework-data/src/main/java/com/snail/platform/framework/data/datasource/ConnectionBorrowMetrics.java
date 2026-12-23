package com.snail.platform.framework.data.datasource;

import java.sql.SQLTransientConnectionException;
import java.sql.SQLException;
import java.util.concurrent.atomic.LongAdder;

/**
 * 单个模块连接借出过程的轻量并发累计计数；读取 {@code sum} 得到弱一致快照，供可选的 Micrometer 指标导出。
 */
final class ConnectionBorrowMetrics {

    /** 成功借出连接的累计次数。 */
    private final LongAdder completedAcquisitions = new LongAdder();
    /** 成功借出连接的累计耗时，单位纳秒。 */
    private final LongAdder totalAcquisitionNanos = new LongAdder();
    /** 借出失败中，等待连接池超时的累计次数。 */
    private final LongAdder timeoutFailures = new LongAdder();

    /**
     * 记录一次成功借出及耗时。
     *
     * @param nanos 池借出连接耗时，单位纳秒
     */
    void recordAcquired(long nanos) {
        completedAcquisitions.increment();
        // 负耗时按 0 累计，避免抵消真实的耗时样本。
        totalAcquisitionNanos.add(Math.max(0L, nanos));
    }

    /**
     * 记录借出失败；连接池等待超时单独计数，其他失败不伪装成超时。
     *
     * @param failure 数据源抛出的失败
     */
    void recordFailure(SQLException failure) {
        // 只有连接池等待超时计入该指标，其余 SQL 失败不混入超时次数。
        if (failure instanceof SQLTransientConnectionException) {
            timeoutFailures.increment();
        }
    }

    /**
     * 获取成功借出连接的累计次数。
     *
     * @return 成功借出次数，弱一致快照
     */
    long completedAcquisitions() {
        return completedAcquisitions.sum();
    }

    /**
     * 获取成功借出连接的累计耗时。
     *
     * @return 累计耗时，单位纳秒，弱一致快照
     */
    long totalAcquisitionNanos() {
        return totalAcquisitionNanos.sum();
    }

    /**
     * 获取等待连接池超时的累计失败次数。
     *
     * @return 超时失败次数，弱一致快照
     */
    long timeoutFailures() {
        return timeoutFailures.sum();
    }
}
