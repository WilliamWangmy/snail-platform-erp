package com.snail.platform.framework.event.subscribe;

import com.snail.platform.framework.event.EventContractException;
import com.snail.platform.framework.event.EventTypes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 启动时冻结的本地订阅注册表。
 */
public final class EventSubscriptionRegistry {

    /** 消费者名称允许稳定编码、数字、点和连字符。 */
    private static final Pattern CONSUMER_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,127}");

    /** 以消费者名称索引的不可变订阅集合。 */
    private final Map<String, EventSubscription<?>> byName;

    /**
     * 校验并冻结全部订阅。
     *
     * @param subscriptions Spring 声明的订阅 Bean
     * @throws EventContractException 重名、非法事件类型或载荷类型为空时
     */
    public EventSubscriptionRegistry(Collection<? extends EventSubscription<?>> subscriptions) {
        Map<String, EventSubscription<?>> snapshot = new LinkedHashMap<>();
        if (subscriptions != null) {
            for (EventSubscription<?> subscription : subscriptions) {
                if (subscription == null) {
                    throw new EventContractException("event subscription must not be null");
                }
                String name = subscription.consumerName();
                if (name == null || !CONSUMER_NAME.matcher(name).matches()) {
                    throw new EventContractException("consumerName must be 1-128 characters of letters, digits, dot, underscore or hyphen");
                }
                if (snapshot.containsKey(name)) {
                    throw new EventContractException("duplicate event consumerName: " + name);
                }
                EventTypes.requireValid(subscription.eventType(), subscription.version());
                if (subscription.payloadType() == null) {
                    throw new EventContractException("payloadType is required for event consumer " + name);
                }
                if (subscription.moduleId() == null || subscription.moduleId().isBlank()
                        || subscription.moduleId().length() > 64) {
                    throw new EventContractException("moduleId is required for event consumer " + name);
                }
                snapshot.put(name, subscription);
            }
        }
        this.byName = Collections.unmodifiableMap(snapshot);
    }

    /**
     * 按消费者名称查找订阅。
     *
     * @param consumerName 消费者名称
     * @return 匹配订阅，缺失时为空
     */
    public Optional<EventSubscription<?>> find(String consumerName) {
        return Optional.ofNullable(byName.get(consumerName));
    }

    /**
     * 查找精确匹配事件类型和主版本的订阅，用于发布时生成投递任务。
     *
     * @param eventType 事件类型
     * @param version 主版本
     * @return 匹配订阅集合
     */
    public List<EventSubscription<?>> matching(String eventType, int version) {
        List<EventSubscription<?>> result = new ArrayList<>();
        for (EventSubscription<?> subscription : byName.values()) {
            if (subscription.eventType().equals(eventType) && subscription.version() == version) {
                result.add(subscription);
            }
        }
        return List.copyOf(result);
    }

    /**
     * 返回全部订阅快照。
     *
     * @return 不可变订阅集合
     */
    public Collection<EventSubscription<?>> all() {
        return byName.values();
    }
}
