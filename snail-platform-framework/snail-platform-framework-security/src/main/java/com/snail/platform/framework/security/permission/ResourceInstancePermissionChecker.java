package com.snail.platform.framework.security.permission;

/**
 * 资源实例级权限扩展 SPI。
 *
 * <p>只定义输入、判定结果与失败关闭契约；具体对象归属与规则由业务实现。
 * 实现必须快速返回：未命中规则、不支持、无法判定、返回 null 或执行失败时必须拒绝，
 * 不得绕过功能权限与租户边界。</p>
 */
public interface ResourceInstancePermissionChecker {

    /**
     * 判断本检查器是否受理该请求；受理语义必须稳定。
     *
     * @param request 资源实例权限请求
     * @return 受理返回 true
     */
    boolean supports(ResourceInstancePermissionRequest request);

    /**
     * 对受理的请求给出判定；未命中规则、无法判定或执行失败时必须显式拒绝。
     *
     * @param request 资源实例权限请求
     * @return 判定结果；返回 null 视为拒绝
     */
    ResourceInstancePermissionDecision check(ResourceInstancePermissionRequest request);
}
