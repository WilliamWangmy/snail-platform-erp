package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalSmallCcMapper;
import com.snail.erp.approval.infrastructure.persistence.po.CcPo;
import java.time.LocalDateTime;
import org.springframework.stereotype.Repository;

/** 审批抄送台账仓储。 */
@Repository
public class ApprovalCcRepository {

    private final ApprovalSmallCcMapper mapper;

    public ApprovalCcRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalSmallCcMapper.class);
    }

    /** 判断实例节点对用户是否已写入抄送。 */
    public boolean exists(long tenantId, long instanceId, String userId, String nodeKey) {
        Long count = mapper.countByNode(tenantId, instanceId, userId, nodeKey);
        return count != null && count > 0;
    }

    /** 写入抄送台账。 */
    public void insert(long id, long tenantId, long instanceId, String userId, String userName, String nodeKey,
                       LocalDateTime createdAt) {
        CcPo po = new CcPo();
        po.id = id;
        po.tenantId = tenantId;
        po.instanceId = instanceId;
        po.userId = userId;
        po.userName = userName;
        po.nodeKey = nodeKey;
        po.createdAt = createdAt;
        mapper.insertCc(po);
    }
}
