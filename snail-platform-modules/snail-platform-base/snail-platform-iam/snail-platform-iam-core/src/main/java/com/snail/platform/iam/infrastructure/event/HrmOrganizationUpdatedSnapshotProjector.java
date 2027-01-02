package com.snail.platform.iam.infrastructure.event;

import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.iam.config.IamModule;
import org.springframework.stereotype.Component;

/**
 * HRM 组织更新事件消费方：把组织名称、层级、状态变化投影到 iam_org_snapshot。
 *
 * <p>订阅 snail.hrm.organization.updated.v1（载荷契约见 hrm-api OrganizationSnapshot 窄视图）；
 * 节点移动（parentId/物化路径变化）时由投影支持重算后代路径；陈旧版本事件告警跳过。</p>
 */
@Component
public class HrmOrganizationUpdatedSnapshotProjector implements EventSubscription<OrgSnapshotPayload> {

    /** 投影支持。 */
    private final OrgSnapshotProjectionSupport support;

    /**
     * 创建消费方。
     *
     * @param support 投影支持
     */
    public HrmOrganizationUpdatedSnapshotProjector(OrgSnapshotProjectionSupport support) {
        this.support = support;
    }

    @Override
    public String moduleId() {
        return IamModule.MODULE_ID;
    }

    @Override
    public String consumerName() {
        return "iam-hrm-organization-updated-snapshot";
    }

    @Override
    public String eventType() {
        // 生产方契约常量为 hrm-api HrmEventTypes.ORGANIZATION_UPDATED；IAM 不依赖 hrm-api，按稳定字面量精确匹配
        return "snail.hrm.organization.updated.v1";
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public Class<OrgSnapshotPayload> payloadType() {
        return OrgSnapshotPayload.class;
    }

    @Override
    public void onEvent(EventEnvelope<OrgSnapshotPayload> event) {
        Long tenantId = event.tenantId();
        if (tenantId == null || tenantId <= 0) {
            throw new EventPermanentException("organization updated event misses tenantId");
        }
        support.apply(tenantId, event.payload());
    }
}
