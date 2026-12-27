package com.snail.platform.iam.infrastructure.convert;

import com.snail.platform.iam.api.dto.audit.AuditView;
import com.snail.platform.iam.infrastructure.persistence.po.audit.AuditLogPo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

/**
 * 审计 PO → 视图映射器；detail 原样返回（写入侧已保证脱敏）。
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface AuditConverter {

    /**
     * 审计行转视图。
     *
     * @param po 审计 PO
     * @return 审计视图
     */
    AuditView toView(AuditLogPo po);
}
