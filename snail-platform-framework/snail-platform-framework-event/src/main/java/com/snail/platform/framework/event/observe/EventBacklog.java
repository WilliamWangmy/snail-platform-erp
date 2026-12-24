package com.snail.platform.framework.event.observe;

import java.time.Instant;

/**
 * 单个生产者模块的持久化投递积压快照，只包含计数与时间，不包含事件载荷或身份数据。
 *
 * @param producerModule 生产者模块 id
 * @param pending 当前可立即领取的 PENDING 投递数
 * @param retryWait 正在等待退避到期的 RETRY_WAIT 投递数
 * @param processing 正在处理的 PROCESSING 投递数
 * @param dead 已进入 DEAD 的投递数
 * @param skipped 已显式跳过的 SKIPPED 投递数
 * @param oldestPendingAt 最老 PENDING/RETRY_WAIT 投递的创建时刻
 * @param oldestProcessingAt 最老 PROCESSING 投递的创建时刻
 */
public record EventBacklog(
        String producerModule,
        long pending,
        long retryWait,
        long processing,
        long dead,
        long skipped,
        Instant oldestPendingAt,
        Instant oldestProcessingAt) {

    /**
     * 为尚无投递记录的模块创建零值快照。
     *
     * @param producerModule 生产者模块 id
     * @return 零值快照
     */
    public static EventBacklog empty(String producerModule) {
        return new EventBacklog(producerModule, 0L, 0L, 0L, 0L, 0L, null, null);
    }

    /**
     * 为暂时无法读取的模块创建不可用快照，计数使用负值哨兵避免把存储故障伪装成零积压。
     *
     * @param producerModule 生产者模块 id
     * @return 不可用快照
     */
    public static EventBacklog unavailable(String producerModule) {
        return new EventBacklog(producerModule, -1L, -1L, -1L, -1L, -1L, null, null);
    }

    /**
     * 判断快照是否来自一次成功读取。
     *
     * @return 成功读取返回 true
     */
    public boolean isAvailable() {
        return pending >= 0;
    }
}
