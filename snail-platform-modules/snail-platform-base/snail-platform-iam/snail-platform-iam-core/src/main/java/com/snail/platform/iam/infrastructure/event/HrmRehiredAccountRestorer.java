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
 * HRM 再入职事件消费方：恢复离职冻结的员工账号并同步显示名。
 *
 * <p>订阅 snail.hrm.employee.rehired.v1，将员工映射账号由 DISABLED 恢复为 ACTIVE
 * （复用账号应用服务启用链路：乐观锁 + Keycloak 启用 + 审计），并同步员工规范姓名；
 * 历史角色与权限数据在冻结期间未清理，恢复后即继承原权限。</p>
 *
 * <p>重复投递由框架 Inbox 幂等拦截；账号未处于冻结态时仅做显示名同步，
 * 待激活账号不抢占激活流程（激活仍由首次改密触发）。</p>
 */
@Component
public class HrmRehiredAccountRestorer implements EventSubscription<HrmRehiredAccountRestorer.Payload> {

    /** 消费安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmRehiredAccountRestorer.class);

    /** HRM 员工生命周期事件支撑。 */
    private final HrmLifecycleAccountSupport support;

    /** 账号应用服务：复用启用链路。 */
    private final AccountApplicationService accounts;

    /**
     * 创建消费方。
     *
     * @param support 员工事件支撑
     * @param accounts 账号应用服务
     */
    public HrmRehiredAccountRestorer(HrmLifecycleAccountSupport support, AccountApplicationService accounts) {
        this.support = support;
        this.accounts = accounts;
    }

    /**
     * 载荷窄视图：仅消费恢复所需字段（Jackson 按名称匹配，未知字段忽略）。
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
        return "iam-hrm-rehired-restorer";
    }

    @Override
    public String eventType() {
        // 生产方契约常量为 hrm-api HrmEventTypes.EMPLOYEE_REHIRED；IAM 不依赖 hrm-api，按稳定字面量精确匹配
        return "snail.hrm.employee.rehired.v1";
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
            throw new EventPermanentException("rehired payload misses employeeId/employeeNo");
        }
        long tenantId = event.tenantId();
        AccountPo account = support.findAccountByEmployeeId(tenantId, payload.employeeId());
        if (account == null) {
            LOGGER.warn("hrm rehired has no mapped account, tenantId={} employeeId={} employeeNo={}",
                    tenantId, payload.employeeId(), payload.employeeNo());
            return;
        }
        if (AccountStatus.DISABLED.name().equals(account.getStatus())) {
            // 启用链路内部按传入版本乐观锁更新，完成后重读版本号再做显示名同步
            accounts.enable(account.getId(), account.getVersion());
            LOGGER.info("hrm rehired account restored, tenantId={} accountId={} employeeId={}",
                    tenantId, account.getId(), payload.employeeId());
        } else {
            LOGGER.info("hrm rehired account not frozen (status={}), skip restore, tenantId={} accountId={}",
                    account.getStatus(), tenantId, account.getId());
        }
        // 显示名同步独立于状态恢复：内部重读账号行取最新版本，避免同事务内版本冲突
        support.syncDisplayName(tenantId, account.getId(), payload.employeeName());
    }
}
