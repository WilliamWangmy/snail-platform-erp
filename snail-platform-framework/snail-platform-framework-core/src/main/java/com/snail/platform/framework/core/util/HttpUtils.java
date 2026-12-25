package com.snail.platform.framework.core.util;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Objects;

/**
 * HTTP/URL 通用工具。
 */
public final class HttpUtils {

    private HttpUtils() {
    }

    /**
     * 拼装 HTTP Basic 认证头值。
     *
     * @param username 用户名
     * @param password 口令
     * @return "Basic xxxxx" 形式的头值
     * @throws NullPointerException 用户名或口令为空时
     */
    public static String basicAuth(String username, String password) {
        Objects.requireNonNull(username, "username must not be null");
        Objects.requireNonNull(password, "password must not be null");
        // 按 UTF-8 编码 user:pass 后 Base64
        String credentials = username + ":" + password;
        String encoded = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }

    /**
     * 去掉 URL 末尾的全部斜杠；根路径保留为 "/"。
     *
     * @param url 原始 URL
     * @return 去尾斜杠后的 URL
     */
    public static String stripTrailingSlash(String url) {
        if (url == null || url.isEmpty()) {
            return url;
        }
        int end = url.length();
        // 从末尾回退，统一处理多个连续尾斜杠
        while (end > 0 && url.charAt(end - 1) == '/') {
            end--;
        }
        // 全部为斜杠（含根路径 "/"）时保留一个斜杠，避免清空根路径
        return end == 0 ? "/" : url.substring(0, end);
    }

    /**
     * 拼接 URL 路径片段，自动处理中间斜杠。
     *
     * @param base 基础 URL
     * @param path 路径片段
     * @return 拼接后的 URL
     */
    public static String joinPath(String base, String path) {
        if (base == null || base.isEmpty()) {
            return path;
        }
        if (path == null || path.isEmpty()) {
            return base;
        }
        String left = stripTrailingSlash(base);
        int start = 0;
        // 跳过路径片段开头的全部斜杠，避免拼出连续斜杠
        while (start < path.length() && path.charAt(start) == '/') {
            start++;
        }
        String right = path.substring(start);
        if ("/".equals(left)) {
            // 根路径已带斜杠，直接拼接避免得到以 "//" 开头的路径
            return left + right;
        }
        return left + "/" + right;
    }
}
