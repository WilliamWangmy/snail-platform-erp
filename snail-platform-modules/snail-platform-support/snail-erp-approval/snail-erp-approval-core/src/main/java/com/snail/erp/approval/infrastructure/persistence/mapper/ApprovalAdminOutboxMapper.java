package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.OutboxEventPo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审批管理端发件箱查询 Mapper；后台作业列表显式绑定租户，不依赖线程租户上下文。
 */
@Mapper
public interface ApprovalAdminOutboxMapper extends BaseMapper<OutboxEventPo> {

    /**
     * 查询租户最近 100 条发件箱事件用于管理列表。
     *
     * @param tenantId 可信租户 ID
     * @return 按创建时间倒序的发件箱事件
     */
    @Select("SELECT id, event_id, event_type, aggregate_type, aggregate_id, status, retry_count, next_retry_at, "
            + "last_error, created_at, sent_at FROM erp_approval_outbox_event "
            + "WHERE tenant_id = #{tenantId} ORDER BY created_at DESC LIMIT 100")
    @InterceptorIgnore(tenantLine = "true")
    List<OutboxEventPo> selectRecentForJobs(@Param("tenantId") long tenantId);

    /**
     * 统计租户内待投递或失败的发件箱事件数量。
     *
     * @param tenantId 可信租户 ID
     * @return 待处理事件数
     */
    @Select("SELECT COUNT(*) FROM erp_approval_outbox_event "
            + "WHERE tenant_id = #{tenantId} AND status IN ('NEW','FAILED')")
    @InterceptorIgnore(tenantLine = "true")
    long countPending(@Param("tenantId") long tenantId);
}
