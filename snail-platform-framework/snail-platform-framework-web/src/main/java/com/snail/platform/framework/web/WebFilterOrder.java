package com.snail.platform.framework.web;

/**
 * Web 过滤器链统一顺序常量。
 *
 * <p>按设计约束过滤器顺序至少满足 Trace → Locale → Security → MVC：
 * Spring Security 过滤链默认顺序为 {@code -100}（SecurityProperties.DEFAULT_FILTER_ORDER），
 * 框架过滤器必须早于该值，保证 401/403 错误响应也能按请求 Locale 本地化并携带 traceId。</p>
 *
 * <p>同时必须晚于 Boot 的 RequestContextFilter（{@code -105}）：
 * Framework 7 的 RequestContextFilter 会在入口以 {@code request.getLocale()} 初始化
 * LocaleContextHolder，LocaleFilter 必须在其后运行并用协商结果覆盖，
 * 才能成为 Locale 的唯一事实源。</p>
 */
public final class WebFilterOrder {

    /**
     * TraceFilter 顺序：位于过滤器链最外层，先于 LocaleFilter 与 Security 过滤链。
     */
    public static final int TRACE_FILTER = -300;

    /**
     * LocaleFilter 顺序：晚于 RequestContextFilter（-105，避免其以 request.getLocale()
     * 覆盖协商结果），早于 Security 过滤链（-100）。
     */
    public static final int LOCALE_FILTER = -104;

    /**
     * Spring Security 过滤链代理注册顺序：与 SecurityProperties.DEFAULT_FILTER_ORDER 一致。
     * 应用排除 Boot SecurityFilterAutoConfiguration 时由 framework-security 自行注册。
     */
    public static final int SECURITY_FILTER_CHAIN = -100;

    /**
     * 安全显式身份绑定兜底清理过滤器顺序：位于 Security 过滤链（-100）之后，
     * 在请求退出时清理框架显式身份绑定，防止线程复用残留身份。
     */
    public static final int SECURITY_CONTEXT_CLEANUP = -90;

    private WebFilterOrder() {
    }
}
