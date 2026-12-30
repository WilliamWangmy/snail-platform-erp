package com.snail.erp.approval.application;

import java.util.concurrent.atomic.AtomicLong;

/** 平台主键生成器，生成时间有序的正 BIGINT。 */
final class ApprovalIds {

    private static final AtomicLong SEQUENCE = new AtomicLong(System.currentTimeMillis() << 20);

    private ApprovalIds() {
    }

    /** 下一个主键。 */
    static long next() {
        return SEQUENCE.incrementAndGet();
    }
}
