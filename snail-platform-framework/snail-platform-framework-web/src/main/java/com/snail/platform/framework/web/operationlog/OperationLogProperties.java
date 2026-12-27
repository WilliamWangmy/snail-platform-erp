package com.snail.platform.framework.web.operationlog;

import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 操作日志配置；对应 application.yml 的 snail.operation-log 配置组。
 */
@ConfigurationProperties(prefix = "snail.operation-log")
public class OperationLogProperties {

    /** 总开关；关闭时切面不装配。 */
    private boolean enabled = true;

    /** 参数摘要序列化截断上限（字符）。 */
    private int maxDetailLength = 2000;

    /** 默认掩码字段名：命中即以 *** 替换，防敏感载荷入审计。 */
    private Set<String> maskedKeys = new LinkedHashSet<>(Set.of(
            "password", "oldPassword", "newPassword", "secret", "token", "credential", "privateCipher"));

    /**
     * 是否启用操作日志。
     *
     * @return true 表示启用
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 设置总开关。
     *
     * @param enabled 总开关
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * 获取摘要截断上限。
     *
     * @return 字符数上限
     */
    public int getMaxDetailLength() {
        return maxDetailLength;
    }

    /**
     * 设置摘要截断上限。
     *
     * @param maxDetailLength 字符数上限
     */
    public void setMaxDetailLength(int maxDetailLength) {
        this.maxDetailLength = maxDetailLength;
    }

    /**
     * 获取默认掩码字段名集合。
     *
     * @return 掩码字段名集合
     */
    public Set<String> getMaskedKeys() {
        return maskedKeys;
    }

    /**
     * 设置默认掩码字段名集合。
     *
     * @param maskedKeys 掩码字段名集合
     */
    public void setMaskedKeys(Set<String> maskedKeys) {
        this.maskedKeys = maskedKeys;
    }
}
