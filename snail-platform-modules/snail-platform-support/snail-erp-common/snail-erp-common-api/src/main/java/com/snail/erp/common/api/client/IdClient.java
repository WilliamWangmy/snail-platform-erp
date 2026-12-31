package com.snail.erp.common.api.client;

import com.snail.erp.common.api.id.IssuedNumber;
import java.util.List;

/**
 * 业务单据取号客户端契约：支持本地调用、URL 直连与服务名发现三种模式。
 *
 * <p>调用方只依赖规则编码，不感知号段与存储实现。</p>
 */
public interface IdClient {

    /**
     * 按规则取下一个编号，失败时抛出运行时异常且不返回占位编号。
     *
     * @param ruleCode 租户内编号规则编码
     * @return 已分配编号与对应序列
     */
    IssuedNumber next(String ruleCode);

    /**
     * 原子预取一批连续编号，返回数量必须等于请求数量。
     *
     * @param ruleCode 租户内编号规则编码
     * @param count 请求数量，1 到最大批量之间
     * @return 本次分配的编号列表，按序列升序
     */
    List<IssuedNumber> batchNext(String ruleCode, int count);
}
