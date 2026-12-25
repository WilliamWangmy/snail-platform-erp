package com.snail.platform.framework.test;

/**
 * 测试基座：统一自动化测试的 Profile 读取约定。
 */
public final class SnailTestSupport {

    /** Spring Profile 配置的系统属性名。 */
    private static final String PROFILE_PROPERTY = "spring.profiles.active";

    /** 未配置或仅含空白项时使用的自动化测试 Profile。 */
    private static final String DEFAULT_TEST_PROFILE = "test";

    private SnailTestSupport() {
    }

    /**
     * 读取首个非空测试 Profile，不修改系统属性、环境变量或 Spring 上下文。
     *
     * @return spring.profiles.active 逗号分隔后的首个非空项；缺失或全为空白时返回 test
     */
    public static String activeProfile() {
        String configured = System.getProperty(PROFILE_PROPERTY);
        if (configured == null) {
            return DEFAULT_TEST_PROFILE;
        }
        for (String item : configured.split(",", -1)) {
            String profile = item.trim();
            if (!profile.isEmpty()) {
                return profile;
            }
        }
        return DEFAULT_TEST_PROFILE;
    }
}
