package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.snail.erp.approval.infrastructure.persistence.po.AdminLogPo;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

/** 模型发布等操作写入的审批管理日志 Mapper。 */
@Mapper
public interface ApprovalModelAdminLogMapper {

    @Insert("INSERT INTO erp_approval_admin_log (id, tenant_id, operator_id, action, target_type, target_id, "
            + "detail_json, reason, created_at) VALUES (#{id}, #{tenantId}, #{operatorId}, #{action}, #{targetType}, "
            + "#{targetId}, #{detailJson,jdbcType=LONGVARCHAR}, #{reason,jdbcType=VARCHAR}, "
            + "#{createdAt,jdbcType=TIMESTAMP})")
    int insertAdminLog(AdminLogPo log);
}
