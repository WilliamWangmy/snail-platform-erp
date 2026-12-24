package com.snail.platform.framework.event.integration;

import com.snail.platform.framework.event.context.EventLocaleContext;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import com.snail.platform.framework.i18n.SupportedLocaleMatcher;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * framework-i18n 可选适配：规范化事件语言并还原消费线程 Locale。
 */
public final class I18nEventLocaleContext implements EventLocaleContext {

    /** 与宿主相同的受支持 Locale 匹配器。 */
    private final SupportedLocaleMatcher matcher;

    /**
     * 创建 Locale 适配。
     *
     * @param matcher Locale 规范化与匹配器
     */
    public I18nEventLocaleContext(SupportedLocaleMatcher matcher) {
        this.matcher = Objects.requireNonNull(matcher, "matcher");
    }

    @Override
    public String currentLocale() {
        Locale locale = SnailLocaleContext.get();
        return locale == null ? null : locale.toLanguageTag();
    }

    @Override
    public String resolve(String tag) {
        Locale candidate = SupportedLocaleMatcher.normalizeTag(tag);
        return matcher.match(List.of(candidate)).toLanguageTag();
    }

    @Override
    public Scope open(String tag) {
        Locale previous = SnailLocaleContext.get();
        Locale target = tag == null ? matcher.getFallbackLocale() : matcher.match(List.of(SupportedLocaleMatcher.normalizeTag(tag)));
        SnailLocaleContext.set(target);
        return () -> {
            if (previous == null) {
                SnailLocaleContext.clear();
            } else {
                SnailLocaleContext.set(previous);
            }
        };
    }
}
