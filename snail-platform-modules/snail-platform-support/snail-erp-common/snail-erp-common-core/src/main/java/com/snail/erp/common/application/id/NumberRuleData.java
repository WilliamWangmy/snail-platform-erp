package com.snail.erp.common.application.id;

import java.time.Instant;

/**
 * 编号规则应用层数据模型，由持久层仓库转换返回。
 */
public class NumberRuleData {

    /** 主键。 */
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 规则编码，租户内唯一。 */
    public String ruleCode;
    /** 规则名称。 */
    public String name;
    /** 业务类型编码。 */
    public String bizType;
    /** 前缀。 */
    public String prefix;
    /** 后缀。 */
    public String suffix;
    /** 日期段模板。 */
    public String datePattern;
    /** 流水位数。 */
    public Integer seqLength;
    /** 重置周期。 */
    public String resetCycle;
    /** 号段步长。 */
    public Integer stepSize;
    /** 状态 ENABLED/DISABLED。 */
    public String status;
    /** 创建人 ID。 */
    public Long creatorId;
    /** 创建人显示名。 */
    public String creatorName;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 更新人 ID。 */
    public Long updaterId;
    /** 更新人显示名。 */
    public String updaterName;
    /** 更新时间 UTC。 */
    public Instant updateTime;
    /** 乐观锁版本。 */
    public Integer version;
}
