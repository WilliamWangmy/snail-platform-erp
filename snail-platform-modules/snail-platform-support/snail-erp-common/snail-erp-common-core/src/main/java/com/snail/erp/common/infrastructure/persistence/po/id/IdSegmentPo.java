package com.snail.erp.common.infrastructure.persistence.po.id;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 编号号段水位持久化对象，对应 common_id_segment。
 */
@TableName("common_id_segment")
public class IdSegmentPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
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

    /** @return 主键 */
    public Long getId() { return id; }
    /** @param id 主键 */
    public void setId(Long id) { this.id = id; }
    /** @return 租户 ID */
    public Long getTenantId() { return tenantId; }
    /** @param tenantId 租户 ID */
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** @return 规则 ID */
    public Long getRuleId() { return ruleId; }
    /** @param ruleId 规则 ID */
    public void setRuleId(Long ruleId) { this.ruleId = ruleId; }
    /** @return 周期键 */
    public String getCycleKey() { return cycleKey; }
    /** @param cycleKey 周期键 */
    public void setCycleKey(String cycleKey) { this.cycleKey = cycleKey; }
    /** @return 已分配最大序号 */
    public Long getAllocatedMax() { return allocatedMax; }
    /** @param allocatedMax 已分配最大序号 */
    public void setAllocatedMax(Long allocatedMax) { this.allocatedMax = allocatedMax; }
    /** @return 号段步长 */
    public Integer getStepSize() { return stepSize; }
    /** @param stepSize 号段步长 */
    public void setStepSize(Integer stepSize) { this.stepSize = stepSize; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    /** @return 乐观锁版本 */
    public Integer getVersion() { return version; }
    /** @param version 乐观锁版本 */
    public void setVersion(Integer version) { this.version = version; }
}
