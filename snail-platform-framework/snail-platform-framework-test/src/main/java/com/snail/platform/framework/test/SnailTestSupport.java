package com.snail.platform.framework.test;

/**
 * 测试基座占位：统一测试 Profile 与公共测试配置入口。
 */
public final class SnailTestSupport {

    private SnailTestSupport() {
    }

    public static String activeProfile() {
        return System.getProperty("spring.profiles.active", "dev");
    }
}
