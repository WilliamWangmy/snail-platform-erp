package com.snail.erp.common.api.facade;

/**
 * 通用支撑服务——单据编号契约。
 *
 * <p>模块间同步调用的进程内契约：其他业务模块（如采购、库存）通过本接口
 * 获取业务单据编号，不得自行维护各自的编号序列，保证编号规则全局统一。
 * 远程调用形态下由该契约生成对应的 Feign 接口。</p>
 */
public interface NumberingFacade {

    /**
     * 获取指定业务类型的下一个编号。
     *
     * <p>编号格式为 {@code 业务键-yyyyMMdd-6位当日序号}，序号按业务键独立递增；
     * 同一业务键在同一事务内的多次调用不会产生重复编号。</p>
     *
     * @param bizKey 业务键，用于区分单据类型（如 purchase-order），不得为空白
     * @return 生成的编号
     * @throws IllegalArgumentException 业务键为空白时抛出
     */
    String nextNumber(String bizKey);
}
