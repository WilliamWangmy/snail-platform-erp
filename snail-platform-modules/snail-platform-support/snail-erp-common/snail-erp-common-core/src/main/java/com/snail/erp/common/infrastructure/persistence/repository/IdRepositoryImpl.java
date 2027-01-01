package com.snail.erp.common.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.snail.erp.common.api.id.NumberRuleDto;
import com.snail.erp.common.application.id.NumberRuleData;
import com.snail.erp.common.application.id.NumberSegmentData;
import com.snail.erp.common.application.repository.IdRepository;
import com.snail.erp.common.infrastructure.persistence.mapper.id.IdRuleMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.id.IdSegmentMapper;
import com.snail.erp.common.infrastructure.persistence.po.id.IdRulePo;
import com.snail.erp.common.infrastructure.persistence.po.id.IdSegmentPo;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.erp.common.config.CommonPersistence;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 编号规则与号段水位的持久化仓库实现，封装编号相关 Mapper 查询与 PO 转换。
 */
@Repository
public class IdRepositoryImpl implements IdRepository {

    /** 编号规则 Mapper。 */
    private final IdRuleMapper ruleMapper;
    /** 号段水位 Mapper。 */
    private final IdSegmentMapper segmentMapper;

    /**
     * 创建编号仓库实现。
     *
     * @param persistence common 模块持久化门面
     */
    public IdRepositoryImpl(CommonPersistence persistence) {
        this.ruleMapper = persistence.mapper(IdRuleMapper.class);
        this.segmentMapper = persistence.mapper(IdSegmentMapper.class);
    }

    @Override
    public void insertRule(NumberRuleData data) {
        IdRulePo po = toRulePo(data);
        ruleMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public void updateRule(NumberRuleData data) {
        ruleMapper.updateById(toRulePo(data));
    }

    @Override
    public NumberRuleData selectRuleByCode(long tenantId, String ruleCode) {
        return toRuleData(ruleMapper.selectByCode(tenantId, ruleCode));
    }

    @Override
    public NumberRuleData selectRuleByCodeForUpdate(long tenantId, String ruleCode) {
        return toRuleData(ruleMapper.selectByCodeForUpdate(tenantId, ruleCode));
    }

    @Override
    public NumberRuleData selectRuleByIdAndTenant(long tenantId, long id) {
        return toRuleData(ruleMapper.selectByIdAndTenant(tenantId, id));
    }

    @Override
    public NumberRuleData selectRuleByIdAndTenantForUpdate(long tenantId, long id) {
        return toRuleData(ruleMapper.selectByIdAndTenantForUpdate(tenantId, id));
    }

    @Override
    public PageResult<NumberRuleDto> listRules(long tenantId, String ruleCode, String status, String bizType,
                                               int page, int size) {
        QueryWrapper<IdRulePo> wrapper = new QueryWrapper<>();
        wrapper.eq("tenant_id", tenantId);
        if (ruleCode != null && !ruleCode.isBlank()) {
            wrapper.eq("rule_code", ruleCode);
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq("status", status);
        }
        if (bizType != null && !bizType.isBlank()) {
            wrapper.eq("biz_type", bizType);
        }
        long total = ruleMapper.selectCount(wrapper);
        wrapper.orderByAsc("id").last("LIMIT " + size + " OFFSET " + ((long) (page - 1) * size));
        List<NumberRuleDto> items = ruleMapper.selectList(wrapper).stream().map(IdRepositoryImpl::toRuleDto).toList();
        return PageResult.of(items, total, page, size);
    }

    @Override
    public NumberSegmentData selectSegment(long tenantId, long ruleId, String cycleKey) {
        return toSegmentData(segmentMapper.selectByCycle(tenantId, ruleId, cycleKey));
    }

    @Override
    public void insertSegment(NumberSegmentData data) {
        IdSegmentPo po = toSegmentPo(data);
        segmentMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public void updateSegment(NumberSegmentData data) {
        segmentMapper.updateById(toSegmentPo(data));
    }

    /**
     * 规则 PO 转应用层数据。
     */
    private static NumberRuleData toRuleData(IdRulePo po) {
        if (po == null) {
            return null;
        }
        NumberRuleData data = new NumberRuleData();
        data.id = po.id;
        data.tenantId = po.tenantId;
        data.ruleCode = po.ruleCode;
        data.name = po.name;
        data.bizType = po.bizType;
        data.prefix = po.prefix;
        data.suffix = po.suffix;
        data.datePattern = po.datePattern;
        data.seqLength = po.seqLength;
        data.resetCycle = po.resetCycle;
        data.stepSize = po.stepSize;
        data.status = po.status;
        data.creatorId = po.creatorId;
        data.creatorName = po.creatorName;
        data.createTime = po.createTime;
        data.updaterId = po.updaterId;
        data.updaterName = po.updaterName;
        data.updateTime = po.updateTime;
        data.version = po.version;
        return data;
    }

    /**
     * 应用层数据转规则 PO。
     */
    private static IdRulePo toRulePo(NumberRuleData data) {
        IdRulePo po = new IdRulePo();
        po.id = data.id;
        po.tenantId = data.tenantId;
        po.ruleCode = data.ruleCode;
        po.name = data.name;
        po.bizType = data.bizType;
        po.prefix = data.prefix;
        po.suffix = data.suffix;
        po.datePattern = data.datePattern;
        po.seqLength = data.seqLength;
        po.resetCycle = data.resetCycle;
        po.stepSize = data.stepSize;
        po.status = data.status;
        po.creatorId = data.creatorId;
        po.creatorName = data.creatorName;
        po.createTime = data.createTime;
        po.updaterId = data.updaterId;
        po.updaterName = data.updaterName;
        po.updateTime = data.updateTime;
        po.version = data.version;
        return po;
    }

    /**
     * 规则 PO 转对外视图。
     */
    private static NumberRuleDto toRuleDto(IdRulePo po) {
        return new NumberRuleDto(po.id, po.ruleCode, po.name, po.bizType, po.prefix, po.suffix,
                po.datePattern, po.seqLength, po.resetCycle, po.stepSize, po.status, po.version,
                po.createTime, po.updateTime);
    }

    /**
     * 号段 PO 转应用层数据。
     */
    private static NumberSegmentData toSegmentData(IdSegmentPo po) {
        if (po == null) {
            return null;
        }
        NumberSegmentData data = new NumberSegmentData();
        data.id = po.id;
        data.tenantId = po.tenantId;
        data.ruleId = po.ruleId;
        data.cycleKey = po.cycleKey;
        data.allocatedMax = po.allocatedMax;
        data.stepSize = po.stepSize;
        data.createTime = po.createTime;
        data.updateTime = po.updateTime;
        data.version = po.version;
        return data;
    }

    /**
     * 应用层数据转号段 PO。
     */
    private static IdSegmentPo toSegmentPo(NumberSegmentData data) {
        IdSegmentPo po = new IdSegmentPo();
        po.id = data.id;
        po.tenantId = data.tenantId;
        po.ruleId = data.ruleId;
        po.cycleKey = data.cycleKey;
        po.allocatedMax = data.allocatedMax;
        po.stepSize = data.stepSize;
        po.createTime = data.createTime;
        po.updateTime = data.updateTime;
        po.version = data.version;
        return po;
    }
}
