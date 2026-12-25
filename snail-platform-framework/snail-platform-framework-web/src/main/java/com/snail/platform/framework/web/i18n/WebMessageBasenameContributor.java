package com.snail.platform.framework.web.i18n;

import java.util.Map;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

/**
 * Web 模块消息资源 basename 并入器。
 *
 * <p>Web 模块的框架级错误文案由本模块自带的
 * {@code classpath:i18n/web/messages} 资源包提供；本贡献器在容器刷新早期
 * （Bean 定义阶段，早于任何 Bean 实例化）将该 basename 追加到
 * {@code snail.i18n.message-basename} 属性，借助 framework-i18n 既有的
 * 多 basename 机制并入项目唯一的 MessageSource，应用无需手工追加。</p>
 *
 * <p>规则：</p>
 * <ul>
 * <li>应用已配置 basename 时在配置值之后追加（ResourceBundleMessageSource 按顺序解析，
 * 前面的 basename 优先，应用自定义文案可覆盖框架默认文案）；</li>
 * <li>应用未配置时提供完整默认值 {@code classpath:i18n/messages,classpath:i18n/web/messages}，
 * 与 framework-i18n 的默认 basename 保持一致；</li>
 * <li>已包含 web basename 时不重复追加，保证幂等。</li>
 * </ul>
 */
public class WebMessageBasenameContributor implements BeanFactoryPostProcessor, EnvironmentAware, Ordered {

    /** 国际化消息 basename 属性名（framework-i18n 定义）。 */
    public static final String MESSAGE_BASENAME_PROPERTY = "snail.i18n.message-basename";

    /** Web 模块自带消息资源 basename。 */
    public static final String WEB_MESSAGE_BASENAME = "classpath:i18n/web/messages";

    /** framework-i18n 默认公共 basename，应用未配置任何 basename 时作为完整默认值使用。 */
    private static final String DEFAULT_COMMON_BASENAME = "classpath:i18n/messages";

    /** 并入属性源的名称，便于识别与排查。 */
    private static final String PROPERTY_SOURCE_NAME = "snailWebMessageBasename";

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public int getOrder() {
        // 尽早执行，保证先于任何 Bean 的属性绑定
        return Ordered.HIGHEST_PRECEDENCE;
    }

    /**
     * 将 web 消息 basename 追加到 {@code snail.i18n.message-basename} 属性。
     */
    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        if (!(environment instanceof ConfigurableEnvironment configurableEnvironment)) {
            return;
        }
        String existing = configurableEnvironment.getProperty(MESSAGE_BASENAME_PROPERTY);
        // 幂等：按逗号拆分并逐项 trim 后精确匹配；名称相近的其他 basename（如 .../messages-v2）不视为已包含
        if (containsBasename(existing, WEB_MESSAGE_BASENAME)) {
            return;
        }
        String merged = (existing == null || existing.isBlank())
                ? DEFAULT_COMMON_BASENAME + "," + WEB_MESSAGE_BASENAME
                : existing.trim() + "," + WEB_MESSAGE_BASENAME;
        PropertySource<?> contributor = new MapPropertySource(PROPERTY_SOURCE_NAME,
                Map.of(MESSAGE_BASENAME_PROPERTY, merged));
        configurableEnvironment.getPropertySources().addFirst(contributor);
    }

    private static boolean containsBasename(String configured, String target) {
        if (configured == null || configured.isBlank()) {
            return false;
        }
        for (String item : configured.split(",")) {
            if (item.trim().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
