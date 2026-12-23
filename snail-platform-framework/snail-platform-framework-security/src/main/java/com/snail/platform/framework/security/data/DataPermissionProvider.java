package com.snail.platform.framework.security.data;

/**
 * 数据权限扩展 SPI。
 *
 * <p>提供者只负责把可信主体和业务查询语义转换为结构化授权范围；
 * 不依赖 MyBatis-Plus，不生成 SQL 或 MyBatis 查询包装器，不保存具体业务规则。
 * 实现必须快速返回且不得阻塞查询链路；查询条件由 framework-data 或
 * 业务查询层以参数化方式应用。</p>
 */
public interface DataPermissionProvider {

    /**
     * 判断本提供者是否受理该请求；受理语义必须稳定，避免同一请求
     * 在不同调用间被不同提供者受理造成结果漂移。
     *
     * @param request 数据权限判定请求
     * @return 受理返回 true
     */
    boolean supports(DataPermissionRequest request);

    /**
     * 对受理的请求给出判定；未命中规则、范围非法或执行失败时必须显式拒绝，
     * 不得抛出异常把失败转嫁给调用方。
     *
     * @param request 数据权限判定请求
     * @return 判定结果；返回 null 视为拒绝
     */
    DataPermissionDecision decide(DataPermissionRequest request);
}
