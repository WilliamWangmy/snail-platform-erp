package com.snail.platform.framework.data.tenant;

import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.audit.AuditActorProvider;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 运维、报表等跨租户访问的受控入口：逐次校验授权、临时绑定目标租户、执行后恢复并记录结果。
 * 不关闭租户拦截器，也不允许普通业务通过请求参数自行指定目标租户。
 */
public final class ControlledTenantExecutor {

    /** 租户处理器，用于在受控作用域内绑定目标租户。 */
    private final SnailTenantLineHandler tenantHandler;
    /** 可信操作者提供者，授权与审计均以它的返回值为准。 */
    private final AuditActorProvider actorProvider;
    /** 跨租户访问授权 SPI，每次执行前校验目标租户。 */
    private final TenantAccessAuthorizer authorizer;
    /** 审计结果落点，成功、拒绝与失败事件均写入此落点。 */
    private final CrossTenantAuditSink auditSink;
    /** 统一时钟，用于生成审计事件的完成时刻。 */
    private final SnailClock clock;

    /**
     * 创建受控跨租户执行器。
     *
     * @param tenantHandler 当前启用的租户处理器
     * @param actorProvider 可信操作者提供者
     * @param authorizer 安全域授权判定
     * @param auditSink 结果审计落点
     * @param clock 统一 UTC 时钟
     * @throws NullPointerException 任一依赖为 null 时抛出
     */
    public ControlledTenantExecutor(
            SnailTenantLineHandler tenantHandler,
            AuditActorProvider actorProvider,
            TenantAccessAuthorizer authorizer,
            CrossTenantAuditSink auditSink,
            SnailClock clock) {
        this.tenantHandler = Objects.requireNonNull(tenantHandler, "tenantHandler");
        this.actorProvider = Objects.requireNonNull(actorProvider, "actorProvider");
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer");
        this.auditSink = Objects.requireNonNull(auditSink, "auditSink");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * 为单个目标租户绑定可信上下文并执行普通 Mapper 调用；退出或异常时恢复原绑定。
     * 审计写入失败时向调用方抛出异常，不静默忽略。
     *
     * @param targetTenantId 已授权的目标租户
     * @param purpose 操作用途，非空且不超过 128 字符
     * @param reason 操作原因，非空且不超过 512 字符
     * @param action 在目标租户上下文中执行的动作
     * @param <T> 返回类型
     * @return 动作返回值
     * @throws IllegalArgumentException 目标租户 ID 非正，或 purpose/reason 为空、超长时抛出
     * @throws IllegalStateException 缺少可信操作者上下文时抛出
     * @throws SecurityException 操作者未获授权访问目标租户时抛出，拒绝事件先落审计
     */
    public <T> T execute(long targetTenantId, String purpose, String reason, Supplier<T> action) {
        // 先校验目标租户与用途信息，避免非法请求进入授权与数据访问。
        if (targetTenantId <= 0) {
            throw new IllegalArgumentException("target tenant id must be positive");
        }
        String checkedPurpose = requireText(purpose, "purpose", 128);
        String checkedReason = requireText(reason, "reason", 512);
        Objects.requireNonNull(action, "action");
        AuditActor actor = actorProvider.currentActor();
        if (actor == null) {
            // 无可信操作者时直接拒绝（fail closed），不执行动作也不写审计。
            throw new IllegalStateException("Trusted audit actor context is missing");
        }
        if (!authorizer.canAccess(actor, targetTenantId)) {
            // 未授权时先记录拒绝审计，再抛出安全异常；审计写入失败同样向上抛出。
            record(actor, targetTenantId, checkedPurpose, checkedReason, false,
                    SecurityException.class.getName());
            throw new SecurityException("Actor is not authorized for target tenant " + targetTenantId);
        }
        try {
            // 仅在受控作用域内切换租户，动作结束（含异常）后由处理器恢复原绑定。
            T result = tenantHandler.runWithTenant(targetTenantId, action);
            // 动作成功后再写成功审计；审计写入失败会抛出，不返回成功结果。
            record(actor, targetTenantId, checkedPurpose, checkedReason, true, null);
            return result;
        } catch (RuntimeException | Error failure) {
            try {
                // 执行或审计抛出异常时补充记录失败事件；仅保存异常类型名，不落业务数据或异常原文。
                record(actor, targetTenantId, checkedPurpose, checkedReason, false,
                        failure.getClass().getName());
            } catch (RuntimeException auditFailure) {
                // 审计再失败时保留原始异常，将审计异常作为 suppressed 附加。
                failure.addSuppressed(auditFailure);
            }
            throw failure;
        }
    }

    /**
     * 组装并写入一条跨租户执行审计事件。
     *
     * @param actor 可信操作者
     * @param targetTenantId 目标租户 ID
     * @param purpose 已校验的操作用途
     * @param reason 已校验的操作原因
     * @param succeeded 是否成功
     * @param failureType 失败类型全限定名；成功时为 null
     * @throws NullPointerException 时钟返回 null 时抛出
     * @throws RuntimeException 审计落点写入失败时向上抛出
     */
    private void record(
            AuditActor actor,
            long targetTenantId,
            String purpose,
            String reason,
            boolean succeeded,
            String failureType) {
        Instant occurredAt = Objects.requireNonNull(clock.now(), "clock returned null");
        auditSink.record(new CrossTenantAuditEvent(
                actor, targetTenantId, purpose, reason, occurredAt, succeeded, failureType));
    }

    /**
     * 校验必填文本非空白并限制裁剪后的长度，返回去除首尾空白的结果。
     *
     * @param value 待校验文本
     * @param name 字段名，用于异常消息
     * @param maxLength 裁剪后允许的最大字符数
     * @return 去除首尾空白后的文本
     * @throws IllegalArgumentException 文本为 null、空白或超长时抛出
     */
    private static String requireText(String value, String name, int maxLength) {
        // 先拦截空白文本，再按裁剪后的长度限制上限。
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(name + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }
}
