package com.snail.platform.framework.i18n;

import com.snail.platform.framework.core.context.ContextSnapshotProvider;
import java.util.Locale;

/**
 * Locale 上下文快照提供者，供异步任务传播与恢复使用。
 */
public class LocaleContextSnapshotProvider implements ContextSnapshotProvider {

    /**
     * 获取提供者名称。
     *
     * @return 固定名称 locale
     */
    @Override
    public String name() {
        return "locale";
    }

    /**
     * 捕获当前 Locale，无上下文时返回 null。
     *
     * @return 当前 Locale 或 null
     */
    @Override
    public Object capture() {
        return SnailLocaleContext.get();
    }

    /**
     * 恢复 Locale 快照，null 清理目标线程上下文，非 Locale 类型直接拒绝。
     *
     * @param snapshot Locale 或 null
     */
    @Override
    public void restore(Object snapshot) {
        if (snapshot == null) {
            SnailLocaleContext.clear();
            return;
        }
        if (!(snapshot instanceof Locale locale)) {
            throw new IllegalArgumentException(
                    "Locale 快照类型非法: " + snapshot.getClass().getName());
        }
        SnailLocaleContext.set(locale);
    }

    /**
     * 清理当前线程 Locale 上下文。
     */
    @Override
    public void clear() {
        SnailLocaleContext.clear();
    }
}
