package com.snail.platform.framework.excel;

/**
 * 表头、枚举显示名等文本的可选本地化解析器。
 *
 * <p>与 framework-i18n 解耦，业务可传入框架 i18n 适配器或自定义实现；未提供时使用列定义的字面值。</p>
 */
@FunctionalInterface
public interface ExcelTextResolver {

    /**
     * 解析消息 key 对应的显示文本。
     *
     * @param key 表头或枚举显示名的消息 key
     * @return 解析后的文本；返回 null 或空文本时由调用方回退到字面值或 key
     */
    String resolve(String key);
}
