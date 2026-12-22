package com.snail.platform.framework.core.context;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * traceId 生成与格式校验工具。
 */
public final class TraceIdGenerator {

    /** 允许沿用的 traceId 形状：字母、数字与连字符，长度 8-64，防止日志注入。 */
    private static final Pattern VALID_FORMAT = Pattern.compile("[A-Za-z0-9-]{8,64}");

    private TraceIdGenerator() {
    }

    /**
     * 生成新的 traceId。
     *
     * @return 新的 traceId
     */
    public static String generate() {
        // 使用标准 UUID 字符串，单机与分布式环境均具备足够随机性
        return UUID.randomUUID().toString();
    }

    /**
     * 校验 traceId 格式是否合法。
     *
     * @param traceId 待校验 traceId
     * @return 合法返回 true，空值或格式不符返回 false
     */
    public static boolean isValid(String traceId) {
        return traceId != null && VALID_FORMAT.matcher(traceId).matches();
    }

    /**
     * 解析传入 traceId：合法则沿用，否则生成新值。
     *
     * @param incoming 请求传入的 traceId
     * @return 合法 traceId
     */
    public static String resolveIncoming(String incoming) {
        // 合法传入值直接复用，保证跨服务链路衔接
        if (isValid(incoming)) {
            return incoming;
        }
        // 缺失或非法时生成新值，不因为坏头拒绝请求
        return generate();
    }
}
