package com.snail.platform.framework.core.constant;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * 通用技术常量。
 */
public final class SnailConstants {

    /** 默认字符集。 */
    public static final Charset UTF_8 = StandardCharsets.UTF_8;

    /** 统一 UTC 时区。 */
    public static final ZoneId UTC = ZoneOffset.UTC;

    /** 空字符串常量，避免重复字面量。 */
    public static final String EMPTY = "";

    private SnailConstants() {
    }
}
