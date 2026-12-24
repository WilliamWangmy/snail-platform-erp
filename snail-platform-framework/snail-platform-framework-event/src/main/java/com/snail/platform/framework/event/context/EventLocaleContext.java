package com.snail.platform.framework.event.context;

/**
 * 可选国际化模块适配的 Locale 上下文端口。
 */
public interface EventLocaleContext {

    /**
     * 获取当前线程的规范化 Locale。
     *
     * @return 当前语言标记，未设置时为 null
     */
    String currentLocale();

    /**
     * 按受支持集合规范化并匹配语言标记。
     *
     * @param tag BCP 47 语言标记
     * @return 规范化后的受支持语言标记
     */
    String resolve(String tag);

    /**
     * 在当前消费线程绑定 Locale，并在关闭时恢复进入前的值。
     *
     * @param tag 受支持语言标记，null 表示回退语言
     * @return 恢复句柄
     */
    Scope open(String tag);

    /** 可恢复进入前 Locale 的作用域。 */
    @FunctionalInterface
    interface Scope extends AutoCloseable {

        @Override
        void close();
    }
}
