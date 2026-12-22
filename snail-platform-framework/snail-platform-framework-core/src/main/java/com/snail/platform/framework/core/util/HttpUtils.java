package com.snail.platform.framework.core.util;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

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
     */
    public static String basicAuth(String username, String password) {
        // 按 UTF-8 编码 user:pass 后 Base64
        String credentials = username + ":" + password;
        String encoded = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }

    /**
     * 去掉 URL 末尾斜杠。
     *
     * @param url 原始 URL
     * @return 去尾斜杠后的 URL
     */
    public static String stripTrailingSlash(String url) {
        if (url == null || url.isEmpty()) {
            return url;
        }
        // 保留根路径 "/" 不被清空
        if (url.equals("/")) {
            return url;
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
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
        String right = path.startsWith("/") ? path.substring(1) : path;
        return left + "/" + right;
    }
}
