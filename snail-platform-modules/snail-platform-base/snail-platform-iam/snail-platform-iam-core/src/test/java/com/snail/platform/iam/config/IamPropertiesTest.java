package com.snail.platform.iam.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * IAM 启动种子配置单测：覆盖菜单清单模块白名单的匹配语义。
 */
class IamPropertiesTest {

    /**
     * 白名单为空时放行 classpath 上全部已部署模块。
     */
    @Test
    void matchesMenuModuleAllowsAllWhenWhitelistEmpty() {
        IamProperties.Bootstrap bootstrap = new IamProperties.Bootstrap();
        assertTrue(bootstrap.matchesMenuModule("snail-platform-iam"));
        assertTrue(bootstrap.matchesMenuModule("snail-erp-common"));
    }

    /**
     * 白名单按完整模块 ID 或后缀匹配，避免短名称误命中非目标模块。
     */
    @Test
    void matchesMenuModuleByExactOrSuffix() {
        IamProperties.Bootstrap bootstrap = new IamProperties.Bootstrap();
        bootstrap.setMenuModules("snail-platform-iam, hrm");
        assertTrue(bootstrap.matchesMenuModule("snail-platform-iam"));
        assertTrue(bootstrap.matchesMenuModule("snail-platform-hrm"));
        assertFalse(bootstrap.matchesMenuModule("snail-erp-common"));
        assertFalse(bootstrap.matchesMenuModule("snail-erp-sales"));
    }
}
