package com.snail.platform.framework.event.config;

import com.snail.platform.framework.event.store.OutboxRepository;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import com.snail.platform.framework.event.subscribe.InboxRepository;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;

/**
 * 启动时校验启用模块的事件表已通过模块迁移落库，缺失时阻止应用带病启动。
 * 作为启动运行器在 Flyway 模块迁移之后执行，避免在表尚未迁移时误报失败。
 */
public final class EventSchemaVerifier implements ApplicationRunner, Ordered {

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
    public void run(ApplicationArguments args) {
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

    /**
     * 返回排在模块 Flyway 迁移之后、其他业务启动运行器之前执行的顺序。
     *
     * @return 高于普通运行器的顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }
}
