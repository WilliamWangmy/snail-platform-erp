package com.snail.erp.common.infrastructure.event;

/**
 * common 对外发布的领域事件类型常量；均符合框架 snail.<service>.<aggregate>.<event>.v<major> 命名约束。
 */
public final class CommonEventTypes {

    /** 通知消息已持久化，等待异步分发。 */
    public static final String MESSAGE_DISPATCH = "snail.common.message.dispatch.v1";
    /** 公告已进入定时或即时发布窗口。 */
    public static final String ANNOUNCEMENT_PUBLISH = "snail.common.announcement.publish.v1";
    /** 公告被撤回。 */
    public static final String ANNOUNCEMENT_WITHDRAW = "snail.common.announcement.withdraw.v1";

    private CommonEventTypes() {
    }
}
