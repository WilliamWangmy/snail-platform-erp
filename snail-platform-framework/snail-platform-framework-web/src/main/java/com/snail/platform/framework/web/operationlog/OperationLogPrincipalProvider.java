package com.snail.platform.framework.web.operationlog;

/**
 * 操作主体 SPI：切面经此取当前操作者，避免 framework-web 反向依赖 framework-security
 * （后者依赖本模块，构成循环）。由宿主模块（IAM）提供实现，缺失时操作者字段记空。
 */
public interface OperationLogPrincipalProvider {

    /**
     * 取当前操作者账号 ID。
     *
     * @return 账号 ID，未认证或主体缺失时为 null
     */
    Long currentAccountId();

    /**
     * 取当前操作者显示名。
     *
     * @return 显示名，未认证或主体缺失时为 null
     */
    String currentDisplayName();
}
