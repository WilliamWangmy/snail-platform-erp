package com.snail.erp.common.application.repository;

import com.snail.erp.common.api.id.NumberRuleDto;
import com.snail.erp.common.application.id.NumberRuleData;
import com.snail.erp.common.application.id.NumberSegmentData;
import com.snail.platform.framework.core.response.PageResult;

/**
 * 编号规则与号段持久化仓库接口。
 */
public interface IdRepository {

    /**
     * 新增编号规则，并回填主键。
     *
     * @param data 编号规则数据
     */
    void insertRule(NumberRuleData data);

    /**
     * 更新编号规则。
     *
     * @param data 编号规则数据
     */
    void updateRule(NumberRuleData data);

    /**
     * 按规则编码查询规则。
     *
     * @param tenantId 租户 ID
     * @param ruleCode 规则编码
     * @return 规则数据，不存在时返回 null
     */
    NumberRuleData selectRuleByCode(long tenantId, String ruleCode);

    /**
     * 按规则编码加锁查询规则。
     *
     * @param tenantId 租户 ID
     * @param ruleCode 规则编码
     * @return 规则数据，不存在时返回 null
     */
    NumberRuleData selectRuleByCodeForUpdate(long tenantId, String ruleCode);

    /**
     * 按主键查询规则。
     *
     * @param tenantId 租户 ID
     * @param id 规则主键
     * @return 规则数据，不存在时返回 null
     */
    NumberRuleData selectRuleByIdAndTenant(long tenantId, long id);

    /**
     * 按主键加锁查询规则。
     *
     * @param tenantId 租户 ID
     * @param id 规则主键
     * @return 规则数据，不存在时返回 null
     */
    NumberRuleData selectRuleByIdAndTenantForUpdate(long tenantId, long id);

    /**
     * 分页查询编号规则。
     *
     * @param tenantId 租户 ID
     * @param ruleCode 规则编码（可选）
     * @param status 状态（可选）
     * @param bizType 业务类型（可选）
     * @param page 页码
     * @param size 每页条数
     * @return 分页结果
     */
    PageResult<NumberRuleDto> listRules(long tenantId, String ruleCode, String status, String bizType, int page, int size);

    /**
     * 查询号段。
     *
     * @param tenantId 租户 ID
     * @param ruleId 规则主键
     * @param cycleKey 周期键
     * @return 号段数据，不存在时返回 null
     */
    NumberSegmentData selectSegment(long tenantId, long ruleId, String cycleKey);

    /**
     * 新增号段，并回填主键。
     *
     * @param data 号段数据
     */
    void insertSegment(NumberSegmentData data);

    /**
     * 更新号段。
     *
     * @param data 号段数据
     */
    void updateSegment(NumberSegmentData data);
}
