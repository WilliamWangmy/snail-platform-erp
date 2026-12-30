package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.CcPo;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 审批抄送台账持久层。 */
@Mapper
public interface ApprovalSmallCcMapper {

    /** 统计实例、任务节点、用户维度的抄送数量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_cc "
            + "WHERE tenant_id = #{tenantId} AND instance_id = #{instanceId} AND user_id = #{userId} AND node_key = #{nodeKey}")
    Long countByNode(@Param("tenantId") long tenantId, @Param("instanceId") long instanceId,
                     @Param("userId") String userId, @Param("nodeKey") String nodeKey);

    /** 写入抄送台账。 */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_cc (id, tenant_id, instance_id, user_id, user_name, node_key, created_at) "
            + "VALUES (#{id}, #{tenantId}, #{instanceId}, #{userId}, #{userName,jdbcType=VARCHAR}, #{nodeKey}, #{createdAt})")
    int insertCc(CcPo po);
}
