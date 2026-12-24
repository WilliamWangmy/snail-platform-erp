package com.snail.platform.framework.event;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 事件类型命名与主版本规则。
 */
public final class EventTypes {

    /** snail.<service>.<aggregate>.<event>.v<major>，每段均以小写字母开头。 */
    private static final Pattern FORMAT = Pattern.compile(
            "snail\\.([a-z][a-z0-9-]*)\\.([a-z][a-z0-9-]*)\\.([a-z][a-z0-9-]*)\\.v([1-9][0-9]*)");

    private EventTypes() {
    }

    /**
     * 校验事件类型和主版本是否匹配。
     *
     * @param eventType 稳定事件类型
     * @param version 正整数主版本
     * @throws EventContractException 不符合命名或版本不一致时
     */
    public static void requireValid(String eventType, int version) {
        if (eventType == null || eventType.length() > 160) {
            throw new EventContractException("eventType must be non-null and at most 160 characters");
        }
        Matcher matcher = FORMAT.matcher(eventType);
        if (!matcher.matches()) {
            throw new EventContractException("eventType must follow snail.<service>.<aggregate>.<event>.v<major>");
        }
        if (version <= 0 || !String.valueOf(version).equals(matcher.group(4))) {
            throw new EventContractException("version must be positive and match the eventType suffix");
        }
    }

    /**
     * 解析事件类型末尾的主版本。
     *
     * @param eventType 稳定事件类型
     * @return 正整数主版本
     * @throws EventContractException 类型非法或版本超出整数范围时
     */
    public static int majorVersion(String eventType) {
        if (eventType == null || eventType.length() > 160) {
            throw new EventContractException("eventType is invalid");
        }
        Matcher matcher = FORMAT.matcher(eventType);
        if (!matcher.matches()) {
            throw new EventContractException("eventType is invalid");
        }
        try {
            int version = Integer.parseInt(matcher.group(4));
            return version;
        } catch (NumberFormatException e) {
            throw new EventContractException("eventType major version is out of range");
        }
    }
}
