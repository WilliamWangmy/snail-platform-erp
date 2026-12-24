package com.snail.platform.framework.event.config;

import java.util.List;
import java.util.Objects;

/**
 * 应用全部启用模块的只读事件资源集合。
 */
public final class EventModuleResourcesProvider {

    /** 按模块顺序冻结的事件资源。 */
    private final List<EventModuleResources> resources;

    /**
     * 创建资源提供者。
     *
     * @param resources 模块事件资源
     */
    public EventModuleResourcesProvider(List<EventModuleResources> resources) {
        this.resources = List.copyOf(Objects.requireNonNull(resources, "resources"));
    }

    /**
     * 获取全部模块资源。
     *
     * @return 不可变资源列表
     */
    public List<EventModuleResources> all() {
        return resources;
    }
}
