package com.snail.platform.framework.event.config;

import com.snail.platform.framework.event.store.OutboxRepository;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import com.snail.platform.framework.event.subscribe.InboxRepository;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.InitializingBean;

/**
 * 启动时校验启用模块的事件表已通过模块迁移落库，缺失时阻止应用带病启动。
 */
public final class EventSchemaVerifier implements InitializingBean {

    /** 全部启用模块的事件资源。 */
    private final EventModuleResourcesProvider provider;
    /** 冻结的本地订阅，用于定位必须存在 Inbox 表的模块。 */
    private final EventSubscriptionRegistry subscriptions;

    /**
     * 创建启动校验器。
     *
     * @param provider 模块资源
     * @param subscriptions 订阅注册表
     */
    public EventSchemaVerifier(EventModuleResourcesProvider provider, EventSubscriptionRegistry subscriptions) {
        this.provider = Objects.requireNonNull(provider, "provider");
        this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    }

    @Override
    public void afterPropertiesSet() {
        for (EventModuleResources resource : provider.all()) {
            new OutboxRepository(resource.jdbcTemplate()).verifySchema(resource.moduleId());
        }
        Set<String> consumers = new LinkedHashSet<>();
        for (EventSubscription<?> subscription : subscriptions.all()) {
            consumers.add(subscription.moduleId());
        }
        for (String moduleId : consumers) {
            EventModuleResources consumer = provider.all().stream()
                    .filter(resource -> resource.moduleId().equals(moduleId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "framework-event consumer module is not enabled: " + moduleId));
            new InboxRepository(consumer.jdbcTemplate()).verifySchema(moduleId);
        }
    }
}
