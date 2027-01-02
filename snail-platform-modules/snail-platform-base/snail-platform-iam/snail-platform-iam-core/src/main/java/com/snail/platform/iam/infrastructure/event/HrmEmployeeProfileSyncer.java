package com.snail.platform.iam.infrastructure.event;

import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.iam.config.IamModule;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * HRM 员工资料事件消费方：同步员工规范姓名到账号显示名。
 *
 * <p>订阅 snail.hrm.employee.updated.v1（载荷契约见 hrm-api EmployeeBasicSnapshot），
 * 员工规范姓名维护后联动更新账号显示名，保持登录态展示与人事主数据一致。
 * 重复投递由框架 Inbox 幂等拦截；显示名一致时为空操作。</p>
 */
@Component
public class HrmEmployeeProfileSyncer implements EventSubscription<HrmEmployeeProfileSyncer.Payload> {

    /** 消费安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmEmployeeProfileSyncer.class);

    /** HRM 员工生命周期事件支撑。 */
    private final HrmLifecycleAccountSupport support;

    /**
     * 创建消费方。
     *
     * @param support 员工事件支撑
     */
    public HrmEmployeeProfileSyncer(HrmLifecycleAccountSupport support) {
        this.support = support;
    }

    /**
     * 载荷窄视图：仅消费同步所需字段（Jackson 按名称匹配，未知字段忽略）。
     *
     * @param employeeId 员工 ID
     * @param employeeNo 员工工号
     * @param name 员工规范姓名
     */
    public record Payload(Long employeeId, String employeeNo, String name) {
    }

    @Override
    public String moduleId() {
        return IamModule.MODULE_ID;
    }

    @Override
    public String consumerName() {
        return "iam-hrm-profile-syncer";
    }

    @Override
    public String eventType() {
        // 生产方契约常量为 hrm-api HrmEventTypes.EMPLOYEE_UPDATED；IAM 不依赖 hrm-api，按稳定字面量精确匹配
        return "snail.hrm.employee.updated.v1";
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public Class<Payload> payloadType() {
        return Payload.class;
    }

    @Override
    public void onEvent(EventEnvelope<Payload> event) {
        Payload payload = event.payload();
        if (payload == null || payload.employeeId() == null
                || payload.employeeNo() == null || payload.employeeNo().isBlank()) {
            // 缺少员工主键信息属于载荷契约破坏，重试不可能成功，直接死信暴露给运营
            throw new EventPermanentException("employee updated payload misses employeeId/employeeNo");
        }
        long tenantId = event.tenantId();
        AccountPo account = support.findAccountByEmployeeId(tenantId, payload.employeeId());
        if (account == null) {
            LOGGER.info("hrm employee updated has no mapped account, tenantId={} employeeId={}",
                    tenantId, payload.employeeId());
            return;
        }
        support.syncDisplayName(tenantId, account.getId(), payload.name());
    }
}
