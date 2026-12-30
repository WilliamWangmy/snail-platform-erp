package com.snail.erp.common.infrastructure.persistence.po.id;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 编号规则持久化对象，对应 common_id_rule。
 */
@TableName("common_id_rule")
public class IdRulePo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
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

    /** @return 主键 */
    public Long getId() { return id; }
    /** @param id 主键 */
    public void setId(Long id) { this.id = id; }
    /** @return 租户 ID */
    public Long getTenantId() { return tenantId; }
    /** @param tenantId 租户 ID */
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** @return 规则编码 */
    public String getRuleCode() { return ruleCode; }
    /** @param ruleCode 规则编码 */
    public void setRuleCode(String ruleCode) { this.ruleCode = ruleCode; }
    /** @return 规则名称 */
    public String getName() { return name; }
    /** @param name 规则名称 */
    public void setName(String name) { this.name = name; }
    /** @return 业务类型 */
    public String getBizType() { return bizType; }
    /** @param bizType 业务类型 */
    public void setBizType(String bizType) { this.bizType = bizType; }
    /** @return 前缀 */
    public String getPrefix() { return prefix; }
    /** @param prefix 前缀 */
    public void setPrefix(String prefix) { this.prefix = prefix; }
    /** @return 后缀 */
    public String getSuffix() { return suffix; }
    /** @param suffix 后缀 */
    public void setSuffix(String suffix) { this.suffix = suffix; }
    /** @return 日期模板 */
    public String getDatePattern() { return datePattern; }
    /** @param datePattern 日期模板 */
    public void setDatePattern(String datePattern) { this.datePattern = datePattern; }
    /** @return 流水位数 */
    public Integer getSeqLength() { return seqLength; }
    /** @param seqLength 流水位数 */
    public void setSeqLength(Integer seqLength) { this.seqLength = seqLength; }
    /** @return 重置周期 */
    public String getResetCycle() { return resetCycle; }
    /** @param resetCycle 重置周期 */
    public void setResetCycle(String resetCycle) { this.resetCycle = resetCycle; }
    /** @return 号段步长 */
    public Integer getStepSize() { return stepSize; }
    /** @param stepSize 号段步长 */
    public void setStepSize(Integer stepSize) { this.stepSize = stepSize; }
    /** @return 状态 */
    public String getStatus() { return status; }
    /** @param status 状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 创建人 ID */
    public Long getCreatorId() { return creatorId; }
    /** @param creatorId 创建人 ID */
    public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
    /** @return 创建人显示名 */
    public String getCreatorName() { return creatorName; }
    /** @param creatorName 创建人显示名 */
    public void setCreatorName(String creatorName) { this.creatorName = creatorName; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新人 ID */
    public Long getUpdaterId() { return updaterId; }
    /** @param updaterId 更新人 ID */
    public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
    /** @return 更新人显示名 */
    public String getUpdaterName() { return updaterName; }
    /** @param updaterName 更新人显示名 */
    public void setUpdaterName(String updaterName) { this.updaterName = updaterName; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    /** @return 乐观锁版本 */
    public Integer getVersion() { return version; }
    /** @param version 乐观锁版本 */
    public void setVersion(Integer version) { this.version = version; }
}
