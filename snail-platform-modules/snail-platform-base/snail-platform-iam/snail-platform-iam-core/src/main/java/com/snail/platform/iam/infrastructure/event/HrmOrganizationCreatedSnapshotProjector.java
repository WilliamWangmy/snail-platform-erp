package com.snail.platform.iam.infrastructure.event;

import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.iam.config.IamModule;
import org.springframework.stereotype.Component;

/**
 * HRM 组织新建事件消费方：把新建组织投影到 iam_org_snapshot。
 *
 * <p>订阅 snail.hrm.organization.created.v1（载荷契约见 hrm-api OrganizationSnapshot 窄视图），
 * 重复投递由框架 Inbox 幂等拦截；快照已存在时按乱序保护语义走更新分支。</p>
 */
@Component
public class HrmOrganizationCreatedSnapshotProjector implements EventSubscription<OrgSnapshotPayload> {

    /** 投影支持。 */
    private final OrgSnapshotProjectionSupport support;

    /**
     * 创建消费方。
     *
     * @param support 投影支持
     */
    public HrmOrganizationCreatedSnapshotProjector(OrgSnapshotProjectionSupport support) {
        this.support = support;
    }

    @Override
    public String moduleId() {
        return IamModule.MODULE_ID;
    }

    @Override
    public String consumerName() {
        return "iam-hrm-organization-created-snapshot";
    }

    @Override
    public String eventType() {
        // 生产方契约常量为 hrm-api HrmEventTypes.ORGANIZATION_CREATED；IAM 不依赖 hrm-api，按稳定字面量精确匹配
        return "snail.hrm.organization.created.v1";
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
            throw new EventPermanentException("organization created event misses tenantId");
        }
        support.apply(tenantId, event.payload());
    }
}
