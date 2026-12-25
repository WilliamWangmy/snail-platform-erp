package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SupportedLocaleMatcher;
import com.snail.platform.framework.web.WebFilterOrder;
import com.snail.platform.framework.web.error.GlobalWebExceptionHandler;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import com.snail.platform.framework.web.trace.TraceFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Web 层自动装配：trace 过滤器、语言协商与 LocaleResolver 桥接、统一异常出口。
 *
 * <p>装配约束：</p>
 * <ul>
 * <li>排在 {@link I18nAutoConfiguration} 之后，仅在 Servlet Web 应用生效；</li>
 * <li>模块自带错误文案资源 {@code classpath:i18n/web/messages}，由
 * {@link WebMessageBasenameContributor} 在 Bean 定义阶段并入
 * {@code snail.i18n.message-basename}，应用无需手工追加；</li>
 * <li>过滤器顺序固定为 Trace → Locale → Security → MVC，通过 FilterRegistrationBean
 * 显式声明，不依赖 Bean 注册顺序；过滤器覆盖 REQUEST/ERROR/ASYNC 派发，
 * 所有退出路径均清理上下文；</li>
 * <li>默认 Bean 均使用 {@code @ConditionalOnMissingBean}，保留应用自定义的
 * Filter、ControllerAdvice 与错误写出器；LocaleResolver 遵循 Spring Boot 的按名约定，
 * 仅当应用未注册名为 {@code localeResolver} 的 Bean 时才注册桥接；</li>
 * <li>应用可注册同名 {@code snailTraceFilterRegistration}/{@code snailLocaleFilterRegistration}
 * Bean 完整接管过滤器注册。</li>
 * </ul>
 */
@AutoConfiguration(after = I18nAutoConfiguration.class, before = WebMvcAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(I18nProperties.class)
public class WebAutoConfiguration {

    /**
     * 注册 Web 模块消息 basename 并入器（BeanFactoryPostProcessor，静态声明以保证早期执行）。
     *
     * @return basename 并入器
     */
    @Bean
    public static WebMessageBasenameContributor snailWebMessageBasenameContributor() {
        return new WebMessageBasenameContributor();
    }

    /**
     * 注册 TraceFilter。
     *
     * @return 链路追踪过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    public TraceFilter snailTraceFilter() {
        return new TraceFilter();
    }

    /**
     * 注册 TraceFilter 并固定顺序与派发类型。
     *
     * @param traceFilter 链路追踪过滤器
     * @return Trace 过滤器注册
     */
    @Bean
    @ConditionalOnMissingBean(name = "snailTraceFilterRegistration")
    public FilterRegistrationBean<TraceFilter> snailTraceFilterRegistration(TraceFilter traceFilter) {
        FilterRegistrationBean<TraceFilter> registration = new FilterRegistrationBean<>(traceFilter);
        registration.setName("snailTraceFilter");
        registration.setOrder(WebFilterOrder.TRACE_FILTER);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR, DispatcherType.ASYNC);
        return registration;
    }

    /**
     * 注册 Accept-Language 解析器。
     *
     * @return 解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public AcceptLanguageParser snailAcceptLanguageParser() {
        return new AcceptLanguageParser();
    }

    /**
     * 注册 LocaleFilter，依赖国际化配置、语言匹配器与解析器。
     *
     * @param properties 国际化配置
     * @param localeMatcher 受支持语言匹配器
     * @param acceptLanguageParser Accept-Language 解析器
     * @return 语言协商过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    public LocaleFilter snailLocaleFilter(I18nProperties properties, SupportedLocaleMatcher localeMatcher,
                                          AcceptLanguageParser acceptLanguageParser) {
        return new LocaleFilter(properties, localeMatcher, acceptLanguageParser);
    }

    /**
     * 注册 LocaleFilter 并固定顺序与派发类型，保证早于 Security 过滤链。
     *
     * @param localeFilter 语言协商过滤器
     * @return Locale 过滤器注册
     */
    @Bean
    @ConditionalOnMissingBean(name = "snailLocaleFilterRegistration")
    public FilterRegistrationBean<LocaleFilter> snailLocaleFilterRegistration(LocaleFilter localeFilter) {
        FilterRegistrationBean<LocaleFilter> registration = new FilterRegistrationBean<>(localeFilter);
        registration.setName("snailLocaleFilter");
        registration.setOrder(WebFilterOrder.LOCALE_FILTER);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR, DispatcherType.ASYNC);
        return registration;
    }

    /**
     * 注册 MVC LocaleResolver 桥接，使 DispatcherServlet 沿用 LocaleFilter 的解析结果。
     *
     * <p>DispatcherServlet 仅按 bean 名 {@code localeResolver} 查找解析器，因此本 Bean
     * 必须使用该名称注册。{@code @ConditionalOnMissingBean(name = "localeResolver")} 与
     * Spring Boot MVC 自动配置的退让条件一致：应用注册名为 {@code localeResolver} 的 Bean 时，
     * 本桥接与 Boot 默认解析器同时让位；其他名称的同类型 Bean 不会被 DispatcherServlet 优先使用，
     * 应用如需替换须使用 {@code localeResolver} 名称。</p>
     *
     * @param properties 国际化配置
     * @return LocaleResolver 桥接
     */
    @Bean
    @ConditionalOnMissingBean(name = "localeResolver")
    public SnailLocaleContextResolver localeResolver(I18nProperties properties) {
        return new SnailLocaleContextResolver(properties);
    }

    /**
     * 注册统一错误写出器，供安全入口等 MVC 之外的场景复用。
     *
     * @param messageResolver 消息解析器
     * @param properties 国际化配置
     * @return 错误写出器
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailErrorWriter snailErrorWriter(I18nMessageResolver messageResolver, I18nProperties properties) {
        return new SnailErrorWriter(messageResolver, properties);
    }

    /**
     * 注册统一异常处理器。
     *
     * @param messageResolver 消息解析器
     * @param properties 国际化配置
     * @param errorWriter 错误写出器
     * @return 统一异常处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public GlobalWebExceptionHandler snailGlobalWebExceptionHandler(I18nMessageResolver messageResolver,
                                                                    I18nProperties properties,
                                                                    SnailErrorWriter errorWriter) {
        return new GlobalWebExceptionHandler(messageResolver, properties, errorWriter);
    }
}
