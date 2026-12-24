package com.snail.platform.framework.security.permission;

/**
 * 资源实例级权限判定结果。
 *
 * <p>只有显式允许才放行；缺省、空结果、异常或无法判定一律按拒绝处理。</p>
 *
 * @param allowed 是否显式允许
 */
public record ResourceInstancePermissionDecision(boolean allowed) {

    /**
     * 构造显式允许结果。
     *
     * @return 允许结果
     */
    public static ResourceInstancePermissionDecision allow() {
        return new ResourceInstancePermissionDecision(true);
    }

    /**
     * 构造拒绝结果。
     *
     * @return 拒绝结果
     */
    public static ResourceInstancePermissionDecision deny() {
        return new ResourceInstancePermissionDecision(false);
    }
}
