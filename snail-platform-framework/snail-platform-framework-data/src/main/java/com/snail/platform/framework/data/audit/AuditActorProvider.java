package com.snail.platform.framework.data.audit;

/**
 * 可信审计主体 SPI，由安全域或受控任务适配层提供；禁止从请求参数或业务 DTO 读取审计身份。
 */
@FunctionalInterface
public interface AuditActorProvider {

    /**
     * 获取当前可信操作者；缺失时返回 null，数据层在写入前拒绝匿名。
     *
     * @return 当前操作者
     */
    AuditActor currentActor();
}
