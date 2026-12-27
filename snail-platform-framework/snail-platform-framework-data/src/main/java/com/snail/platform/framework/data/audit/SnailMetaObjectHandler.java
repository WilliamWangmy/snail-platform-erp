package com.snail.platform.framework.data.audit;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.snail.platform.framework.core.clock.SnailClock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
     * 新增填充：按实体实际声明的审计属性逐一写入（创建人 ID、创建人显示名、创建时间、
     * 更新人 ID、更新时间）。创建时间与更新时间共用同一 UTC 时刻。
     *
     * <p>只追加型表（如密码历史、SSO 会话、审计日志）不含全部审计列，其 PO 只声明
     * 实际存在的列；本填充器只为已声明的属性赋值，避免向不存在的列写值。
     * 实体声明的任一审计属性缺少可读写访问器时仍拒绝写入（fail-closed）。</p>
     *
     * @throws IllegalStateException 实体声明的审计属性缺少访问器，或缺少可信操作者
     * @throws NullPointerException 时钟返回 null
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        // 只为实体声明且具备读写访问器的审计属性填充，缺访问器仍按 fail-closed 拒绝
        List<String> declared = new ArrayList<>();
        for (String field : FILL_FIELDS) {
            if (metaObject.hasSetter(field) && metaObject.hasGetter(field)) {
                declared.add(field);
            } else if (metaObject.hasGetter(field) || metaObject.hasSetter(field)) {
                AuditFields.requireAuditableProperties(metaObject, field);
            }
        }
        if (declared.isEmpty()) {
            // 实体不含任何审计属性（如 iam_audit_log），不做填充
            return;
        }
        // 先确认可信操作者，缺失时拒绝写入
        AuditActor actor = requireActor();
        // 创建时间与更新时间共用同一 UTC 时刻
        Instant now = Objects.requireNonNull(clock.now(), "clock returned null");
        // 逐一覆盖新增实体的审计字段
        for (String field : declared) {
            metaObject.setValue(field, valueFor(field, actor, now));
        }
    }

    /**
     * 更新填充：仅刷新实体声明的更新人 ID 与更新时间属性，不改写创建信息。
     * 缺少可信操作者或时钟返回 null 时拒绝写入。
     *
     * @throws IllegalStateException 实体声明的更新审计属性缺少访问器，或缺少可信操作者
     * @throws NullPointerException 时钟返回 null
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        List<String> declared = new ArrayList<>();
        for (String field : List.of(AuditFields.UPDATER_ID, AuditFields.UPDATE_TIME)) {
            if (metaObject.hasSetter(field) && metaObject.hasGetter(field)) {
                declared.add(field);
            } else if (metaObject.hasGetter(field) || metaObject.hasSetter(field)) {
                AuditFields.requireAuditableProperties(metaObject, field);
            }
        }
        if (declared.isEmpty()) {
            // 实体不声明更新审计属性（如只追加表），不做更新填充
            return;
        }
        // 更新同样要求可信操作者
        AuditActor actor = requireActor();
        // 同一次更新只取一次 UTC 时刻
        Instant now = Objects.requireNonNull(clock.now(), "clock returned null");
        for (String field : declared) {
            metaObject.setValue(field, valueFor(field, actor, now));
        }
    }

    /** 审计填充字段顺序。 */
    private static final List<String> FILL_FIELDS = List.of(
            AuditFields.CREATOR_ID, AuditFields.CREATOR_NAME, AuditFields.CREATE_TIME,
            AuditFields.UPDATER_ID, AuditFields.UPDATE_TIME);

    /**
     * 按属性名取填充值。
     *
     * @param field 审计属性名
     * @param actor 可信操作者
     * @param now 当前 UTC 时刻
     * @return 填充值
     */
    private Object valueFor(String field, AuditActor actor, Instant now) {
        return switch (field) {
            case AuditFields.CREATOR_ID, AuditFields.UPDATER_ID -> actor.id();
            case AuditFields.CREATOR_NAME -> actor.displayName();
            case AuditFields.CREATE_TIME, AuditFields.UPDATE_TIME -> now;
            default -> throw new IllegalStateException("Unexpected audit field: " + field);
        };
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

}
