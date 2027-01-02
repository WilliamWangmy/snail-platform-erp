package com.snail.platform.iam.infrastructure.event;

import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.iam.api.enums.AccountStatus;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.config.IamModule;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * HRM 离职事件消费方：冻结离职员工的平台账号。
 *
 * <p>订阅 snail.hrm.employee.offboarded.v1，将员工映射账号置为 DISABLED
 * （复用账号应用服务停用链路：乐观锁 + Keycloak 禁用 + 访问令牌吊销 + 审计），
 * 权限与角色数据保留以支撑复职恢复与历史追溯。重复投递由框架 Inbox 幂等拦截，
 * 账号已停用时按已处理跳过；员工无映射账号（未走自动开户）记告警跳过。</p>
 */
@Component
public class HrmOffboardedAccountFreezer implements EventSubscription<HrmOffboardedAccountFreezer.Payload> {

    /** 消费安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmOffboardedAccountFreezer.class);

    /** HRM 员工生命周期事件支撑。 */
    private final HrmLifecycleAccountSupport support;

    /** 账号应用服务：复用停用链路。 */
    private final AccountApplicationService accounts;

    /**
     * 创建消费方。
     *
     * @param support 员工事件支撑
     * @param accounts 账号应用服务
     */
    public HrmOffboardedAccountFreezer(HrmLifecycleAccountSupport support,
                                       AccountApplicationService accounts) {
        this.support = support;
        this.accounts = accounts;
    }

    /**
     * 载荷窄视图：仅消费冻结所需字段（Jackson 按名称匹配，未知字段忽略）。
     *
     * @param employeeId 员工 ID
     * @param employeeNo 员工工号
     * @param employeeName 员工姓名快照
     */
    public record Payload(Long employeeId, String employeeNo, String employeeName) {
    }

    @Override
    public String moduleId() {
        return IamModule.MODULE_ID;
    }

    @Override
    public String consumerName() {
        return "iam-hrm-offboarded-freezer";
    }

    @Override
    public String eventType() {
        // 生产方契约常量为 hrm-api HrmEventTypes.EMPLOYEE_OFFBOARDED；IAM 不依赖 hrm-api，按稳定字面量精确匹配
        return "snail.hrm.employee.offboarded.v1";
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
            throw new EventPermanentException("offboarded payload misses employeeId/employeeNo");
        }
        long tenantId = event.tenantId();
        AccountPo account = support.findAccountByEmployeeId(tenantId, payload.employeeId());
        if (account == null) {
            // 未走自动开户的员工离职：无账号可冻结，留告警供人工核对，不阻塞事件流
            LOGGER.warn("hrm offboarded has no mapped account, tenantId={} employeeId={} employeeNo={}",
                    tenantId, payload.employeeId(), payload.employeeNo());
            return;
        }
        if (AccountStatus.DISABLED.name().equals(account.getStatus())) {
            LOGGER.info("hrm offboarded account already disabled, tenantId={} accountId={}",
                    tenantId, account.getId());
            return;
        }
        accounts.disable(account.getId(), account.getVersion());
        LOGGER.info("hrm offboarded account frozen, tenantId={} accountId={} employeeId={}",
                tenantId, account.getId(), payload.employeeId());
    }
}
