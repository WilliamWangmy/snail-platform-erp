package com.snail.platform.hrm.config;

import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.audit.AuditActorProvider;
import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * HRM 自定义 SQL 写入所需的可信审计上下文；操作者只取框架 AuditActorProvider，缺失时失败关闭。
 */
@Component
public class HrmAuditContext {

    /** 框架可信操作者提供者。 */
    private final ObjectProvider<AuditActorProvider> actorProviders;
    /** 业务日期与统一时钟提供者。 */
    private final BusinessDateProvider dates;

    /**
     * 创建审计上下文。
     *
     * @param actorProviders 可信操作者提供者
     * @param dates 业务日期与统一时钟提供者
     */
    public HrmAuditContext(ObjectProvider<AuditActorProvider> actorProviders, BusinessDateProvider dates) {
        this.actorProviders = actorProviders;
        this.dates = dates;
    }

    /**
     * 获取当前可信操作者；缺少认证主体时拒绝写入。
     *
     * @return 可信审计主体
     */
    public AuditActor requireActor() {
        AuditActorProvider provider = actorProviders.getIfAvailable();
        AuditActor actor = provider == null ? null : provider.currentActor();
        if (actor == null) {
            throw new IllegalStateException("Trusted audit actor context is missing");
        }
        return actor;
    }

    /**
     * 获取当前可信操作者 ID。
     *
     * @return 操作者 ID
     */
    public long requireActorId() {
        return requireActor().id();
    }

    /**
     * 获取当前 UTC 瞬时，供自定义 SQL 审计列与业务事件共享同一时刻。
     *
     * @return 当前瞬时
     */
    public Instant now() {
        return dates.now();
    }
}
