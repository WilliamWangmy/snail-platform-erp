package com.snail.platform.framework.core.util;

import java.util.regex.Pattern;

/**
 * 文件名与文件大小相关通用工具。
 */
public final class FileUtils {

    /** 1 MB 的字节数。 */
    public static final long BYTES_PER_MB = 1024L * 1024L;

    /** 清洗后文件名最大长度。 */
    public static final int MAX_FILE_NAME_LENGTH = 255;

    /** 文件名非法字符：路径分隔符、Windows 保留字符与控制字符。 */
    private static final Pattern ILLEGAL_CHARS = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]");

    private FileUtils() {
    }

    /**
     * 清洗文件名：去除路径段、替换非法字符、修剪空白，超长时保留尾部（尽量保留扩展名）。
     *
     * @param original 原始文件名
     * @return 清洗后的文件名，可能为空串
     */
    public static String sanitizeFileName(String original) {
        if (original == null) {
            return "";
        }
        String name = original;
        // 去掉浏览器或调用方携带的路径部分
        int lastSlash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (lastSlash >= 0) {
            name = name.substring(lastSlash + 1);
        }
        // 非法字符统一替换为下划线
        name = ILLEGAL_CHARS.matcher(name).replaceAll("_").trim();
        // 超长时截取尾部，尽量保留扩展名
        return name.length() > MAX_FILE_NAME_LENGTH
                ? name.substring(name.length() - MAX_FILE_NAME_LENGTH)
                : name;
    }

    /**
     * 提取文件扩展名（不含点号）。
     *
     * @param fileName 文件名
     * @return 小写扩展名，无扩展名时返回空串
     */
    public static String extensionOf(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        // 无点号或点号位于末尾/开头视为无扩展名
        if (dot <= 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase();
    }

    /**
     * 检查路径是否包含目录穿越片段。
     *
     * @param path 待检查路径
     * @return 存在穿越风险时返回 true
     */
    public static boolean hasPathTraversal(String path) {
        if (path == null || path.isBlank()) {
            return false;
        }
        // 统一分隔符后检查 .. 片段
        String normalized = path.replace('\\', '/');
        return normalized.contains("../") || normalized.equals("..") || normalized.endsWith("/..");
    }

    /**
     * 格式化字节数为可读大小（B/KB/MB/GB）。
     *
     * @param bytes 字节数
     * @return 可读大小字符串
     */
    public static String formatSize(long bytes) {
        if (bytes < 0) {
            throw new IllegalArgumentException("bytes must not be negative");
        }
        // 小于 1KB 直接展示字节
        if (bytes < 1024) {
            return bytes + " B";
        }
        // 逐级换算到 KB/MB/GB/TB
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        int unit = -1;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format("%.2f %s", value, units[unit]);
    }
}
