package com.snail.platform.framework.data.audit;

import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Function;

/**
 * 历史数据迁移、导入或修复的受控审计维护入口。
 *
 * <p>仅用于普通实体审计自动填充无法覆盖的历史信息恢复：调用方须是经审核的受控维护代码，
 * 通过上下文中的可信操作者、统一时刻和目标模块入口显式写入审计列；普通业务更新仍应使用 Mapper。
 * 本入口不关闭租户拦截规则，直接 JDBC 的维护动作需由调用方明确目标租户范围并自行保证数据正确。</p>
 */
public final class AuditMaintenanceExecutor {

    /** 模块数据源注册表，用于取得目标模块的数据访问入口。 */
    private final ModuleDataSourceRegistry dataSources;
    /** 统一 UTC 时钟，为动作上下文与审计事件提供同一时刻。 */
    private final SnailClock clock;
    /** 可信操作者提供者，用于取得执行维护的身份。 */
    private final AuditActorProvider actorProvider;
    /** 维护结果审计落点，记录成功或失败事件。 */
    private final AuditMaintenanceAuditSink auditSink;

    /**
     * 创建受控审计维护执行器。
     *
     * @param dataSources 模块数据源注册表，不得为 null
     * @param clock 统一 UTC 时钟，不得为 null
     * @param actorProvider 可信操作者提供者，不得为 null
     * @param auditSink 维护结果审计落点，不得为 null
     * @throws NullPointerException 任一参数为 null
     */
    public AuditMaintenanceExecutor(
            ModuleDataSourceRegistry dataSources,
            SnailClock clock,
            AuditActorProvider actorProvider,
            AuditMaintenanceAuditSink auditSink) {
        this.dataSources = Objects.requireNonNull(dataSources, "dataSources");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.actorProvider = Objects.requireNonNull(actorProvider, "actorProvider");
        this.auditSink = Objects.requireNonNull(auditSink, "auditSink");
    }

    /**
     * 在指定模块的可信上下文中执行受控维护动作，并记录成功或失败审计。
     * 动作状态码（如受影响行数为 0）由调用方判断并抛出异常以记录失败；审计写入失败不会被吞掉。
     * purpose、reason 去除首尾空白后校验并传入上下文与审计事件；成功时记录成功事件并返回动作结果，
     * 动作或成功审计抛出 RuntimeException/Error 时补记失败事件并原样抛出；补记失败审计抛出
     * RuntimeException 时作为 suppressed 附加。
     *
     * @param moduleId 被维护模块 id，不得为 null
     * @param purpose 维护用途，非空且去除首尾空白后不超过 128 字符
     * @param reason 维护原因，非空且去除首尾空白后不超过 512 字符
     * @param action 受控维护动作，不得为 null
     * @param <T> 返回类型
     * @return 动作返回值
     * @throws NullPointerException moduleId、action 为 null 或时钟返回 null
     * @throws IllegalArgumentException purpose 或 reason 为空白或超长
     * @throws IllegalStateException 缺少可信操作者
     * @throws RuntimeException 动作或审计记录抛出的运行时异常原样传播
     * @throws Error 动作或审计记录抛出的错误原样传播
     */
    public <T> T execute(
            String moduleId,
            String purpose,
            String reason,
            Function<AuditMaintenanceContext, T> action) {
        // 模块 id 与动作不能为 null
        Objects.requireNonNull(moduleId, "moduleId");
        Objects.requireNonNull(action, "action");
        // 用途和原因去除首尾空白后校验非空与长度上限，规整后的值写入上下文和事件
        String checkedPurpose = requireText(purpose, "purpose", 128);
        String checkedReason = requireText(reason, "reason", 512);
        // 取得目标模块的数据访问入口
        ModuleDataAccess access = dataSources.require(moduleId);
        AuditActor operator = actorProvider.currentActor();
        // 匿名维护直接拒绝
        if (operator == null) {
            throw new IllegalStateException("Trusted audit actor context is missing");
        }
        // 上下文与审计事件复用同一个 UTC 时刻
        Instant occurredAt = Objects.requireNonNull(clock.now(), "clock returned null");
        AuditMaintenanceContext context = new AuditMaintenanceContext(
                moduleId, access, operator, occurredAt, checkedPurpose, checkedReason);
        try {
            T result = action.apply(context);
            // 动作成功后再记录成功事件，失败类型为 null
            auditSink.record(new AuditMaintenanceAuditEvent(
                    moduleId, operator, occurredAt, checkedPurpose, checkedReason, true, null));
            return result;
        } catch (RuntimeException | Error failure) {
            // 动作或成功审计抛异常时补记失败事件，失败类型只记录异常类名
            try {
                auditSink.record(new AuditMaintenanceAuditEvent(
                        moduleId, operator, occurredAt, checkedPurpose, checkedReason, false,
                        failure.getClass().getName()));
            } catch (RuntimeException auditFailure) {
                // 失败审计写入异常作为 suppressed 附加，原异常仍是主异常
                failure.addSuppressed(auditFailure);
            }
            throw failure;
        }
    }

    /**
     * 校验文本：去除首尾空白后不得为空，且长度不超过 maxLength。
     *
     * @return 去除首尾空白后的文本
     * @throws IllegalArgumentException 文本为 null、全空白或超长
     */
    private static String requireText(String value, String name, int maxLength) {
        // null 或全空白视为缺失
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        String trimmed = value.trim();
        // 按 trim 后的长度校验上限
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(name + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }
}
