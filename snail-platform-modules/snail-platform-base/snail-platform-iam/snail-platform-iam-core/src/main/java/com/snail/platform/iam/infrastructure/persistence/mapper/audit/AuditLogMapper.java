package com.snail.platform.iam.infrastructure.persistence.mapper.audit;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.audit.AuditLogPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审计日志数据访问；只追加表，租户级查询由服务层显式追加 tenant_id 谓词。
 */
@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLogPo> {
}
