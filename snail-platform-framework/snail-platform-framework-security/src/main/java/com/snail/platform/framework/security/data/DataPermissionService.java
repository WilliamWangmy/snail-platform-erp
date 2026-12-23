package com.snail.platform.framework.security.data;

import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 数据权限判定服务（默认拒绝组合器）。
 *
 * <p>合并规则：无匹配提供者、资源或动作不支持、多个提供者同时受理同一请求
 * （视为规则冲突）、提供者返回 null/拒绝、抛出异常时一律拒绝；
 * 不得静默取并集放宽。多个允许范围的合并需要明确规则，本期保守拒绝。</p>
 */
public final class DataPermissionService {

    private static final Logger log = LoggerFactory.getLogger(DataPermissionService.class);

    /** 已注册的数据权限提供者。 */
    private final List<DataPermissionProvider> providers;

    /**
     * 创建数据权限服务。
     *
     * @param providers 数据权限提供者，可为空列表（此时所有请求均拒绝）
     */
    public DataPermissionService(List<DataPermissionProvider> providers) {
        this.providers = providers == null ? List.of() : List.copyOf(providers);
    }

    /**
     * 对请求执行默认拒绝语义的判定。
     *
     * @param request 数据权限判定请求
     * @return 判定结果；无法明确允许时一律拒绝
     */
    public DataPermissionDecision evaluate(DataPermissionRequest request) {
        Objects.requireNonNull(request, "request");
        DataPermissionProvider matched = null;
        for (DataPermissionProvider provider : providers) {
            boolean supports;
            try {
                supports = provider.supports(request);
            } catch (RuntimeException ex) {
                // supports 异常同样按拒绝处理，不放大为系统错误
                log.warn("Data permission provider supports() failed: {}", ex.getClass().getSimpleName());
                return DataPermissionDecision.deny();
            }
            if (!supports) {
                continue;
            }
            if (matched != null) {
                // 多个提供者同时受理同一请求属于规则冲突，明确拒绝而非取并集
                log.warn("Data permission conflict: multiple providers support the same request");
                return DataPermissionDecision.deny();
            }
            matched = provider;
        }
        if (matched == null) {
            // 没有提供者时所有需要数据权限的访问均被拒绝
            return DataPermissionDecision.deny();
        }
        DataPermissionDecision decision;
        try {
            decision = matched.decide(request);
        } catch (RuntimeException ex) {
            log.warn("Data permission provider decide() failed: {}", ex.getClass().getSimpleName());
            return DataPermissionDecision.deny();
        }
        if (decision == null || !decision.allowed()) {
            return DataPermissionDecision.deny();
        }
        // 决策模型保证允许时至少携带一个合法范围
        return decision;
    }
}
