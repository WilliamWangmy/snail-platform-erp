package com.snail.platform.framework.observability.logging;

import java.util.Collection;

/**
 * 业务敏感键扩展点：模块可声明额外字段名，由统一的脱敏入口按同等规则处理。
 */
@FunctionalInterface
public interface SensitiveKeyProvider {

    /**
     * 返回业务补充的敏感键名；匹配时忽略大小写和分隔符，空白项忽略。
     *
     * @return 额外敏感键，可为空集合
     */
    Collection<String> sensitiveKeys();
}
