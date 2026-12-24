package com.snail.platform.framework.security.permission;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 资源实例级权限判定服务（默认拒绝组合器）。
 *
 * <p>合并规则：请求为空、无匹配检查器、多个检查器同时受理（视为规则冲突）、
 * 检查器返回 null 或拒绝、抛出异常时一律拒绝；不得静默放行或取并集放宽。</p>
 */
public final class ResourceInstancePermissionService {

    private static final Logger log = LoggerFactory.getLogger(ResourceInstancePermissionService.class);

    /** 已注册的资源实例权限检查器。 */
    private final List<ResourceInstancePermissionChecker> checkers;

    /**
     * 创建资源实例权限服务。
     *
     * @param checkers 检查器列表，可为空列表（此时所有请求均拒绝）
     */
    public ResourceInstancePermissionService(List<ResourceInstancePermissionChecker> checkers) {
        this.checkers = checkers == null ? List.of() : List.copyOf(checkers);
    }

    /**
     * 执行默认拒绝语义的资源实例权限判定。
     *
     * @param request 资源实例权限请求
     * @return 判定结果；无法明确允许时一律拒绝
     */
    public ResourceInstancePermissionDecision check(ResourceInstancePermissionRequest request) {
        if (request == null) {
            return ResourceInstancePermissionDecision.deny();
        }
        ResourceInstancePermissionChecker matched = null;
        for (ResourceInstancePermissionChecker checker : checkers) {
            boolean supports;
            try {
                supports = checker.supports(request);
            } catch (RuntimeException ex) {
                log.warn("Resource instance permission checker supports() failed: {}",
                        ex.getClass().getSimpleName());
                return ResourceInstancePermissionDecision.deny();
            }
            if (!supports) {
                continue;
            }
            if (matched != null) {
                log.warn("Resource instance permission conflict: multiple checkers support the same request");
                return ResourceInstancePermissionDecision.deny();
            }
            matched = checker;
        }
        if (matched == null) {
            return ResourceInstancePermissionDecision.deny();
        }
        ResourceInstancePermissionDecision decision;
        try {
            decision = matched.check(request);
        } catch (RuntimeException ex) {
            log.warn("Resource instance permission checker check() failed: {}", ex.getClass().getSimpleName());
            return ResourceInstancePermissionDecision.deny();
        }
        if (decision == null || !decision.allowed()) {
            return ResourceInstancePermissionDecision.deny();
        }
        return decision;
    }
}
