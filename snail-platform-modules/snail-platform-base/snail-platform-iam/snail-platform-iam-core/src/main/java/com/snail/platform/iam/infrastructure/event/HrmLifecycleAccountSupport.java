package com.snail.platform.iam.infrastructure.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.api.dto.account.AccountUpdateRequest;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.config.IamModule;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * HRM 员工事件消费者共享支撑：按员工 ID 定位账号与显示名同步。
 *
 * <p>显示名同步在更新前重新读取账号行获取最新版本号，保证同一消费事务内
 * 先做状态变更（启用/停用）再做同步时不会因旧版本号乐观锁冲突而失败；
 * 显示名一致时为空操作。重复投递由框架 Inbox 幂等拦截，本支撑的预检
 * 只兜底手工操作先行的情况。</p>
 */
@Component
public class HrmLifecycleAccountSupport {

    /** 消费安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmLifecycleAccountSupport.class);

    /** 账号应用服务：复用启停用、信息更新链路的唯一性校验、事件发布与审计。 */
    private final AccountApplicationService accounts;

    /** 模块级 Mapper 获取入口，按员工映射定位账号用。 */
    private final IamPersistence persistence;

    /**
     * 创建支撑。
     *
     * @param accounts 账号应用服务
     * @param persistence IAM 持久化门面
     */
    public HrmLifecycleAccountSupport(AccountApplicationService accounts, IamPersistence persistence) {
        this.accounts = accounts;
        this.persistence = persistence;
    }

    /**
     * 按租户与员工 ID 定位账号；未开户返回 null，由调用方决定跳过或告警。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @return 账号持久化对象，可空
     */
    public AccountPo findAccountByEmployeeId(long tenantId, Long employeeId) {
        if (employeeId == null) {
            return null;
        }
        return persistence.mapper(AccountMapper.class).selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getEmployeeId, employeeId));
    }

    /**
     * 同步账号显示名为员工规范姓名；显示名一致或员工姓名为空时不做任何变更。
     *
     * <p>内部重读账号行取最新版本，避免与同事务内先行的状态变更乐观锁冲突。</p>
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param employeeName 员工规范姓名，可空
     */
    public void syncDisplayName(long tenantId, long accountId, String employeeName) {
        if (employeeName == null || employeeName.isBlank()) {
            return;
        }
        AccountPo fresh = persistence.mapper(AccountMapper.class).selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getId, accountId));
        if (fresh == null || employeeName.equals(fresh.getDisplayName())) {
            return;
        }
        accounts.update(accountId, new AccountUpdateRequest(
                fresh.getVersion(), employeeName, fresh.getLocale(), fresh.getTimeZone()));
        LOGGER.info("hrm event synced account displayName, tenantId={} accountId={}", tenantId, accountId);
    }

    /**
     * 模块标识，供日志与排障定位。
     *
     * @return IAM 模块 ID
     */
    public String moduleId() {
        return IamModule.MODULE_ID;
    }
}
