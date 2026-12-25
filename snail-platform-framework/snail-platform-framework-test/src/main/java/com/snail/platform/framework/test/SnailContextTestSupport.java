package com.snail.platform.framework.test;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

/**
 * 按显式自动装配列表创建独立测试上下文运行器，不扫描额外配置，也不缓存上下文。
 */
public final class SnailContextTestSupport {

    private SnailContextTestSupport() {
    }

    /**
     * 创建仅加载指定自动装配类的非 Web 上下文运行器。
     *
     * @param autoConfigurations 被测自动装配类，至少一个且不能为空元素
     * @return 每次 run 使用独立上下文并负责关闭的 ApplicationContextRunner
     * @throws IllegalArgumentException 自动装配类为空、数组为空或包含 null 时抛出
     */
    public static ApplicationContextRunner contextRunner(Class<?>... autoConfigurations) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(requireAutoConfigurations(autoConfigurations)));
    }

    /**
     * 创建仅加载指定自动装配类的 Servlet Web 上下文运行器，使用模拟 Servlet 环境而不启动真实端口。
     *
     * @param autoConfigurations 被测自动装配类，至少一个且不能为空元素
     * @return 每次 run 使用独立上下文并负责关闭的 WebApplicationContextRunner
     * @throws IllegalArgumentException 自动装配类为空、数组为空或包含 null 时抛出
     */
    public static WebApplicationContextRunner webContextRunner(Class<?>... autoConfigurations) {
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(requireAutoConfigurations(autoConfigurations)));
    }

    /** 校验并复制自动装配列表，拒绝隐式空配置与 null 元素。 */
    private static Class<?>[] requireAutoConfigurations(Class<?>[] autoConfigurations) {
        if (autoConfigurations == null || autoConfigurations.length == 0) {
            throw new IllegalArgumentException("autoConfigurations must contain at least one class");
        }
        Class<?>[] copy = autoConfigurations.clone();
        for (int index = 0; index < copy.length; index++) {
            if (copy[index] == null) {
                throw new IllegalArgumentException("autoConfigurations must not contain null at index " + index);
            }
        }
        return copy;
    }
}
