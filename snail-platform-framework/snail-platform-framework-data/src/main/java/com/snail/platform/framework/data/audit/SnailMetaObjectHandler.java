package com.snail.platform.framework.data.audit;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.snail.platform.framework.core.clock.SnailClock;
import java.time.Instant;
import java.util.Objects;
import org.apache.ibatis.reflection.MetaObject;

/**
 * 审计公共字段填充器：新增覆盖五列，更新只刷新更新人与更新时间，创建信息不作为可更新列改写。
 */
public final class SnailMetaObjectHandler implements MetaObjectHandler {

    /** 统一 UTC 时钟，为创建与更新时间赋值。 */
    private final SnailClock clock;
    /** 可信操作者提供者，为创建人与更新人提供身份。 */
    private final AuditActorProvider actorProvider;

    /**
     * 创建填充器。
     *
     * @param clock 统一 UTC 时钟，不得为 null
     * @param actorProvider 可信操作者提供者，不得为 null
     * @throws NullPointerException 任一参数为 null
     */
    public SnailMetaObjectHandler(SnailClock clock, AuditActorProvider actorProvider) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.actorProvider = Objects.requireNonNull(actorProvider, "actorProvider");
    }

    /**
     * 新增填充：写入创建人 ID、创建人显示名、创建时间以及更新人 ID、更新时间。
     * 创建时间与更新时间共用同一 UTC 时刻；缺少可信操作者或时钟返回 null 时拒绝写入。
     *
     * @throws IllegalStateException 缺少可信操作者
     * @throws NullPointerException 时钟返回 null
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        // 先确认可信操作者，缺失时拒绝写入
        AuditActor actor = requireActor();
        // 创建时间与更新时间共用同一 UTC 时刻
        Instant now = Objects.requireNonNull(clock.now(), "clock returned null");
        // 覆盖新增实体的五列审计字段，实体缺少对应 setter 的字段跳过
        set(metaObject, AuditFields.CREATOR_ID, actor.id());
        set(metaObject, AuditFields.CREATOR_NAME, actor.displayName());
        set(metaObject, AuditFields.CREATE_TIME, now);
        set(metaObject, AuditFields.UPDATER_ID, actor.id());
        set(metaObject, AuditFields.UPDATE_TIME, now);
    }

    /**
     * 更新填充：仅刷新更新人 ID 与更新时间，不改写创建信息。
     * 缺少可信操作者或时钟返回 null 时拒绝写入。
     *
     * @throws IllegalStateException 缺少可信操作者
     * @throws NullPointerException 时钟返回 null
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        // 更新同样要求可信操作者
        AuditActor actor = requireActor();
        // 同一次更新只取一次 UTC 时刻
        Instant now = Objects.requireNonNull(clock.now(), "clock returned null");
        // 仅当实体有更新人 setter 时写入，避免改动不存在的字段
        if (metaObject.hasSetter(AuditFields.UPDATER_ID)) {
            metaObject.setValue(AuditFields.UPDATER_ID, actor.id());
        }
        // 仅当实体有更新时间 setter 时写入
        if (metaObject.hasSetter(AuditFields.UPDATE_TIME)) {
            metaObject.setValue(AuditFields.UPDATE_TIME, now);
        }
    }

    /** 取得当前可信操作者，缺失时拒绝匿名写入。 */
    private AuditActor requireActor() {
        AuditActor actor = actorProvider.currentActor();
        // 无可信身份时拒绝
        if (actor == null) {
            throw new IllegalStateException("Trusted audit actor context is missing");
        }
        return actor;
    }

    /** 仅当实体存在对应字段的 setter 时写入值，否则跳过。 */
    private void set(MetaObject metaObject, String field, Object value) {
        if (metaObject.hasSetter(field)) {
            metaObject.setValue(field, value);
        }
    }
}
