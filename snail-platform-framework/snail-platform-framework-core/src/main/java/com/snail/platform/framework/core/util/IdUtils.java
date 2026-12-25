package com.snail.platform.framework.core.util;

import cn.hutool.core.util.IdUtil;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 技术型标识生成工具。
 *
 * <p>仅用于 traceId、请求 ID 等技术标识，不负责业务单据编号；业务单据编号走 Leaf/common 服务。</p>
 */
public final class IdUtils {

    private IdUtils() {
    }

    /**
     * 生成标准 UUID 字符串（带连字符）。
     *
     * @return UUID 字符串
     */
    public static String uuid() {
        return IdUtil.fastUUID();
    }

    /**
     * 生成无连字符的紧凑 UUID 字符串。
     *
     * @return 32 位十六进制字符串
     */
    public static String simpleUuid() {
        return IdUtil.fastSimpleUUID();
    }

    /**
     * 生成随机数字串，仅用于日志编号、短标识等非安全技术场景。
     *
     * <p>使用 {@link ThreadLocalRandom} 生成，不具备密码学安全性，不得用于验证码、一次性口令或令牌等安全敏感场景。</p>
     *
     * @param length 数字串长度
     * @return 指定长度的纯数字字符串
     */
    public static String randomDigits(int length) {
        if (length < 1) {
            throw new IllegalArgumentException("length must be greater than 0");
        }
        // 逐位拼接 0-9 随机数字
        StringBuilder builder = new StringBuilder(length);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < length; i++) {
            builder.append(random.nextInt(10));
        }
        return builder.toString();
    }
}
