package com.snail.platform.iam.infrastructure.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.iam.api.dto.account.AccountCreateRequest;
import com.snail.platform.iam.api.enums.AccountType;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.config.IamModule;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * HRM 入职事件消费方：自动为已入职员工开通平台账号。
 *
 * <p>订阅 snail.hrm.employee.onboarded.v1（载荷契约见 hrm-api EmployeeMovementPayload），
 * 在 IAM 消费事务内以员工工号为登录名创建 PENDING_ACTIVATION 账号并绑定员工映射；
 * 后续初始密码/激活由凭据服务接管。重复投递由框架 Inbox 幂等拦截，
 * 员工已映射账号时按已处理跳过。</p>
 */
@Component
public class HrmOnboardedAccountProvisioner implements EventSubscription<HrmOnboardedAccountProvisioner.Payload> {

    /** 消费安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmOnboardedAccountProvisioner.class);

    /** 登录名字符集：与 AccountCreateRequest 校验规则一致（字母数字点下划线连字符）。 */
    private static final Pattern USERNAME_SAFE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{3,63}");

    /** 账号应用服务：复用手工开户链路的唯一性校验、事件发布与审计写入。 */
    private final AccountApplicationService accounts;

    /** 模块级 Mapper 获取入口，幂等预检用。 */
    private final IamPersistence persistence;

    /**
     * 创建消费方。
     *
     * @param accounts 账号应用服务
     * @param persistence IAM 持久化门面
     */
    public HrmOnboardedAccountProvisioner(AccountApplicationService accounts, IamPersistence persistence) {
        this.accounts = accounts;
        this.persistence = persistence;
    }

    /**
     * 载荷窄视图：仅消费开户所需字段（Jackson 按名称匹配，未知字段忽略）。
     *
     * @param employeeId 员工 ID
     * @param employeeNo 员工工号
     * @param employeeName 员工姓名
     * @param legalEntityId 法人主体 ID，可空
     */
    public record Payload(Long employeeId, String employeeNo, String employeeName, Long legalEntityId) {
    }

    @Override
    public String moduleId() {
        return IamModule.MODULE_ID;
    }

    @Override
    public String consumerName() {
        return "iam-hrm-onboarded-provisioner";
    }

    @Override
    public String eventType() {
        // 生产方契约常量为 hrm-api HrmEventTypes.EMPLOYEE_ONBOARDED；IAM 不依赖 hrm-api，按稳定字面量精确匹配
        return "snail.hrm.employee.onboarded.v1";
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
            // 缺少开户主键信息属于载荷契约破坏，重试不可能成功，直接死信暴露给运营
            throw new EventPermanentException("onboarded payload misses employeeId/employeeNo");
        }
        Long tenantId = event.tenantId();
        // 幂等预检：员工已映射账号视为已处理（Inbox 之外再兜底一次，防手工开户先行）
        AccountPo existing = persistence.mapper(AccountMapper.class).selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getEmployeeId, payload.employeeId()));
        if (existing != null) {
            LOGGER.info("hrm onboarded account already provisioned, employeeId={} accountId={}",
                    payload.employeeId(), existing.getId());
            return;
        }
        String username = USERNAME_SAFE.matcher(payload.employeeNo()).matches()
                ? payload.employeeNo()
                : "emp." + payload.employeeId();
        accounts.create(new AccountCreateRequest(username, payload.employeeName(),
                AccountType.INTERNAL, payload.employeeId(), payload.employeeNo(), null, payload.legalEntityId()));
        LOGGER.info("hrm onboarded account provisioned, employeeId={} username={}",
                payload.employeeId(), username);
    }
}
