package com.snail.erp.common.application.id;

import java.time.Instant;

/**
 * 编号号段水位应用层数据模型，由持久层仓库转换返回。
 */
public class NumberSegmentData {

    /** 主键。 */
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 规则 ID。 */
    public Long ruleId;
    /** 周期键，NONE 为空字符串。 */
    public String cycleKey;
    /** 已分配到的最大序列。 */
    public Long allocatedMax;
    /** 最近号段步长。 */
    public Integer stepSize;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 最后分配时间 UTC。 */
    public Instant updateTime;
    /** 乐观锁版本。 */
    public Integer version;
}
