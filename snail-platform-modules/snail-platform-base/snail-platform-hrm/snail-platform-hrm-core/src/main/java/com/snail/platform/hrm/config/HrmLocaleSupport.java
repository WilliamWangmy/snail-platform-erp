package com.snail.platform.hrm.config;

import com.snail.platform.framework.i18n.SnailLocaleContext;
import com.snail.platform.framework.i18n.SupportedLocaleMatcher;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * HRM Locale 规则适配：复用框架 SupportedLocaleMatcher 与 SnailLocaleContext，不自行解析 Accept-Language。
 */
@Component
public class HrmLocaleSupport {

    /** 框架受支持语言匹配器。 */
    private final SupportedLocaleMatcher matcher;
    /** HRM 默认回退语言。 */
    private final Locale defaultLocale;

    /**
     * 校验默认回退语言属于受支持 Locale；缺少框架匹配器时使用 zh-CN/en-US 默认集合。
     *
     * @param properties HRM 配置
     * @param matcherProvider 框架语言匹配器
     */
    public HrmLocaleSupport(HrmProperties properties, ObjectProvider<SupportedLocaleMatcher> matcherProvider) {
        SupportedLocaleMatcher available = matcherProvider.getIfAvailable();
        if (available == null) {
            available = new SupportedLocaleMatcher(
                    List.of(Locale.SIMPLIFIED_CHINESE, Locale.US), Locale.SIMPLIFIED_CHINESE);
        }
        if (!available.isSupported(properties.getDefaultLocale())) {
            throw new IllegalStateException("snail.hrm.default-locale must be included in snail.i18n.supported-locales");
        }
        this.matcher = available;
        this.defaultLocale = properties.getDefaultLocale();
    }

    /**
     * 返回当前请求 Locale，未设置时回退 HRM 默认 Locale。
     *
     * @return 生效 Locale
     */
    public Locale currentLocale() {
        return SnailLocaleContext.getOrDefault(defaultLocale);
    }

    /**
     * 返回默认回退 Locale。
     *
     * @return 默认 Locale
     */
    public Locale defaultLocale() {
        return defaultLocale;
    }

    /**
     * 校验并规范化动态名称录入的 Locale；非法或不受支持时返回 hrm.locale.unsupported。
     *
     * @param rawTag 原始 BCP 47 标签
     * @return 规范化且受支持的 Locale
     */
    public Locale requireSupported(String rawTag) {
        Locale normalized;
        try {
            normalized = SupportedLocaleMatcher.normalizeTag(rawTag);
        } catch (RuntimeException ex) {
            throw new com.snail.platform.framework.core.error.BizException(HrmErrorCode.LOCALE_UNSUPPORTED);
        }
        if (!matcher.isSupported(normalized)) {
            throw new com.snail.platform.framework.core.error.BizException(HrmErrorCode.LOCALE_UNSUPPORTED);
        }
        return normalized;
    }

    /**
     * 解析可选显式 locale 查询参数；空白时使用当前请求 Locale，非空时必须是受支持标签。
     *
     * @param explicitTag 显式 locale 参数
     * @return 生效 Locale
     */
    public Locale resolveOptional(String explicitTag) {
        if (explicitTag == null || explicitTag.isBlank()) {
            return currentLocale();
        }
        return requireSupported(explicitTag);
    }

    /**
     * 返回受支持 Locale 集合的匹配器。
     *
     * @return 框架匹配器
     */
    public SupportedLocaleMatcher matcher() {
        return matcher;
    }
}
