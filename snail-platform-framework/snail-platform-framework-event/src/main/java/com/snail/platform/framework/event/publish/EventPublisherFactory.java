package com.snail.platform.framework.event.publish;

import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.SnailEventProperties;
import com.snail.platform.framework.event.context.EventLocaleContext;
import com.snail.platform.framework.event.context.EventTenantContext;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 按业务模块提供绑定独立数据源与事务的发布器，防止跨模块误写 Outbox。
 */
public final class EventPublisherFactory {

    /** 每个已启用模块对应的发布器。 */
    private final Map<String, ModuleEventPublisher> publishers;

    /**
     * 为全部事件资源创建发布器。
     *
     * @param resources 模块事件资源
     * @param subscriptions 冻结订阅注册表
     * @param codec JSON 编解码器
     * @param properties 事件配置
     * @param tenantContext 可选租户适配
     * @param localeContext 可选 Locale 适配
     * @param clock 时钟
     */
    public EventPublisherFactory(
            Collection<EventModuleResources> resources,
            EventSubscriptionRegistry subscriptions,
            EventJsonCodec codec,
            SnailEventProperties properties,
            EventTenantContext tenantContext,
            EventLocaleContext localeContext,
            Clock clock) {
        Objects.requireNonNull(resources, "resources");
        Map<String, ModuleEventPublisher> byModule = new LinkedHashMap<>();
        for (EventModuleResources resource : resources) {
            ModuleEventPublisher publisher = new ModuleEventPublisher(
                    resource, subscriptions, codec, properties, tenantContext, localeContext, clock);
            if (byModule.put(resource.moduleId(), publisher) != null) {
                throw new IllegalArgumentException("duplicate event module resource: " + resource.moduleId());
            }
        }
        this.publishers = Map.copyOf(byModule);
    }

    /**
     * 获取指定模块的发布器。
     *
     * @param moduleId 已启用模块标识
     * @return 绑定该模块事务资源的发布器
     */
    public ModuleEventPublisher forModule(String moduleId) {
        ModuleEventPublisher publisher = publishers.get(moduleId);
        if (publisher == null) {
            throw new IllegalArgumentException("event publisher module is not enabled: " + moduleId);
        }
        return publisher;
    }
}
