package com.snail.platform.iam.infrastructure.event;

import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.config.IamModule;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * HRM 调动事件消费方：同步员工账号的显示名与主法人归属。
 *
 * <p>订阅 snail.hrm.employee.transferred.v1，跨法人调动时更新账号主法人绑定
 * （iam_account_tenant 主绑定行，乐观锁），使后续签发的 JWT legal_entity_id
 * 与人事事实一致，并吊销既有访问令牌避免旧法人上下文残留；同法人调动仅同步
 * 显示名。重复投递由框架 Inbox 幂等拦截，法人归属一致时为空操作。</p>
 */
@Component
public class HrmTransferredAccountUpdater implements EventSubscription<HrmTransferredAccountUpdater.Payload> {

    /** 消费安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmTransferredAccountUpdater.class);

    /** HRM 员工生命周期事件支撑。 */
    private final HrmLifecycleAccountSupport support;

    /** 账号应用服务：复用法人归属同步链路（绑定更新 + 令牌吊销 + 审计）。 */
    private final AccountApplicationService accounts;

    /**
     * 创建消费方。
     *
     * @param support 员工事件支撑
     * @param accounts 账号应用服务
     */
    public HrmTransferredAccountUpdater(HrmLifecycleAccountSupport support, AccountApplicationService accounts) {
        this.support = support;
        this.accounts = accounts;
    }

    /**
     * 载荷窄视图：仅消费调动同步所需字段（Jackson 按名称匹配，未知字段忽略）。
     *
     * @param employeeId 员工 ID
     * @param employeeNo 员工工号
     * @param employeeName 员工姓名快照
     * @param legalEntityId 异动后雇佣法人 ID，可空
     */
    public record Payload(Long employeeId, String employeeNo, String employeeName, Long legalEntityId) {
    }

    @Override
    public String moduleId() {
        return IamModule.MODULE_ID;
    }

    @Override
    public String consumerName() {
        return "iam-hrm-transferred-updater";
    }

    @Override
    public String eventType() {
        // 生产方契约常量为 hrm-api HrmEventTypes.EMPLOYEE_TRANSFERRED；IAM 不依赖 hrm-api，按稳定字面量精确匹配
        return "snail.hrm.employee.transferred.v1";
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
            throw new EventPermanentException("transferred payload misses employeeId/employeeNo");
        }
        long tenantId = event.tenantId();
        AccountPo account = support.findAccountByEmployeeId(tenantId, payload.employeeId());
        if (account == null) {
            LOGGER.warn("hrm transferred has no mapped account, tenantId={} employeeId={} employeeNo={}",
                    tenantId, payload.employeeId(), payload.employeeNo());
            return;
        }
        // 法人归属同步在前：内部重读绑定行取版本，与显示名同步互不干扰（不同表）
        accounts.syncLegalEntity(account.getId(), payload.legalEntityId());
        // 显示名同步独立执行：内部重读账号行取最新版本，避免同事务内版本冲突
        support.syncDisplayName(tenantId, account.getId(), payload.employeeName());
        LOGGER.info("hrm transferred account synced, tenantId={} accountId={} employeeId={}",
                tenantId, account.getId(), payload.employeeId());
    }
}
